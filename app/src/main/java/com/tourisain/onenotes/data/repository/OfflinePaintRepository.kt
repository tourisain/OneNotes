package com.tourisain.onenotes.data.repository

import com.tourisain.onenotes.core.TimeProvider
import com.tourisain.onenotes.data.local.NotebookDao
import com.tourisain.onenotes.data.local.NotebookEntity
import com.tourisain.onenotes.data.local.PaintDao
import com.tourisain.onenotes.data.local.PaintDocumentEntity
import com.tourisain.onenotes.data.local.asDomain
import com.tourisain.onenotes.data.security.BackupCrypto
import com.tourisain.onenotes.data.security.BackupPasswordPolicy
import com.tourisain.onenotes.data.security.ContentCrypto
import com.tourisain.onenotes.data.settings.AppLanguage
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.data.settings.UserPreferences
import com.tourisain.onenotes.domain.model.Notebook
import com.tourisain.onenotes.domain.model.NotebookBackup
import com.tourisain.onenotes.domain.model.PaintDocument
import com.tourisain.onenotes.domain.model.PaintImageStore
import com.tourisain.onenotes.domain.model.PaintLayer
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.json.JSONObject

/**
 * 画作的离线存储。
 *
 * 数据保护是底线：标题与笔画 JSON 一律先经 ContentCrypto 加密再入库，
 * 库里不存在明文。
 *
 * 旧手写笔记退场后这里还管两件事：**笔记库**（库列表 + 画作归属）与**备份**
 * （备份装的是画作，WebDAV 同步走的就是这份 JSON）。
 */
class OfflinePaintRepository @Inject constructor(
    private val paintDao: PaintDao,
    private val notebookDao: NotebookDao,
    private val timeProvider: TimeProvider,
    private val settingsRepository: SettingsRepository,
    private val contentCrypto: ContentCrypto,
    @ApplicationContext context: Context,
) : PaintRepository {
    /**
     * 图片目录（app 私有目录下的 [PaintImageStore.DIR]）。
     *
     * 图片不进数据库列，备份要把它们一起带走 —— 不然换机恢复就只剩空层。
     */
    private val imagesDir: File = PaintImageStore.dir(context.applicationContext.filesDir)

    /** 导入时解密正文的临时文件放这儿（用完就删）。 */
    private val cacheDir: File = context.applicationContext.cacheDir

    /**
     * 备份里的图片往哪写。
     *
     * 备份里的路径不可信 —— 写之前先过一遍 [BackupImageStore.safeImageFile]。
     */
    private val imageSink = BackupImageSink { path ->
        val file = BackupImageStore.safeImageFile(imagesDir, path)
        if (file == null) {
            null
        } else {
            file.parentFile?.mkdirs()
            file.outputStream()
        }
    }

    override fun observeDocuments(): Flow<List<PaintDocument>> =
        paintDao.observeAll()
            .map { entities -> entities.mapNotNull { it.toDomainOrNull() } }
            .catch { emit(emptyList()) }

    override fun observeDocumentsInNotebook(notebookId: String): Flow<List<PaintDocument>> =
        paintDao.observeByNotebook(notebookId)
            .map { entities -> entities.mapNotNull { it.toDomainOrNull() } }
            .catch { emit(emptyList()) }

    override suspend fun getDocument(id: String): PaintDocument? =
        paintDao.getById(id)?.toDomainOrNull()

    override suspend fun createDocument(title: String, now: Long, notebookId: String): PaintDocument {
        val document = PaintDocument(
            id = UUID.randomUUID().toString(),
            title = title,
            createdAt = now,
            updatedAt = now,
            layers = listOf(PaintLayer(id = UUID.randomUUID().toString())),
            notebookId = notebookId,
        )
        saveDocument(document)
        return document
    }

    override suspend fun saveDocument(document: PaintDocument) {
        paintDao.upsert(
            PaintDocumentEntity(
                id = document.id,
                title = contentCrypto.encrypt(document.title),
                createdAt = document.createdAt,
                updatedAt = document.updatedAt,
                contentJson = contentCrypto.encrypt(
                    PaintDocumentCodec.encodeContent(
                        layers = document.layers,
                        paperType = document.paperType,
                        backgroundColor = document.backgroundColor,
                    ),
                ),
                strokeCount = document.strokeCount,
                notebookId = document.notebookId,
            ),
        )
    }

    override suspend fun setNotebook(id: String, notebookId: String) {
        paintDao.setNotebook(id = id, notebookId = notebookId)
    }

    override suspend fun deleteDocument(id: String) {
        paintDao.deleteById(id)
    }

    /**
     * 解不开密文就不给看：宁可这一幅画不出现，也不能把读不出来的内容当成空画布，
     * 否则用户下一次保存会拿空内容盖掉原件。
     */
    private fun PaintDocumentEntity.toDomainOrNull(): PaintDocument? {
        val plainTitle = contentCrypto.decryptOrNull(title) ?: return null
        val plainContent = contentCrypto.decryptOrNull(contentJson) ?: return null
        // 老画作这一列是裸数组，读出来是默认纸张（素纸 + 跟随主题纸面色）。
        val content = PaintDocumentCodec.decodeContent(plainContent)
        return PaintDocument(
            id = id,
            title = plainTitle,
            createdAt = createdAt,
            updatedAt = updatedAt,
            layers = content.layers,
            paperType = content.paperType,
            backgroundColor = content.backgroundColor,
            notebookId = notebookId,
        )
    }

    // ---------------- 笔记库（一等对象） ----------------

    override fun observeNotebooks(): Flow<List<Notebook>> =
        notebookDao.observeNotebooks()
            .map { notebooks -> notebooks.map { it.asDomain() } }
            .catch { emit(emptyList()) }

    override suspend fun createNotebook(name: String): Notebook {
        val safeName = name.sanitizedOrganizationText()
        require(safeName.isNotEmpty()) { "Notebook name must not be blank." }
        // 重名就返回已有的那个：notebooks.name 有唯一索引，插第二个会被 IGNORE 掉。
        notebookDao.getNotebookByName(safeName)?.let { return it.asDomain() }
        val now = timeProvider.now()
        val notebook = NotebookEntity(
            id = UUID.randomUUID().toString(),
            name = safeName,
            sortOrder = 0,
            createdAt = now,
            updatedAt = now,
        )
        notebookDao.upsertNotebook(notebook)
        return notebook.asDomain()
    }

    override suspend fun renameNotebookById(id: String, newName: String): Boolean {
        val notebook = notebookDao.getNotebook(id) ?: return false
        val to = newName.sanitizedOrganizationText()
        if (to.isEmpty() || to == notebook.name) return false
        if (notebookDao.getNotebookByName(to) != null) return false
        notebookDao.renameNotebook(notebook.id, to, timeProvider.now())
        return true
    }

    override suspend fun deleteNotebook(id: String) {
        if (notebookDao.getNotebook(id) == null) return
        // 库里的画退回「未分类」：画本身不删。
        paintDao.clearNotebook(id)
        notebookDao.deleteNotebook(id)
    }

    // ---------------- 备份（v4：备份装的是画作） ----------------

    override suspend fun exportBackupTo(password: String, output: OutputStream): BackupExport {
        require(BackupPasswordPolicy.isStrong(password)) { "Backup password is not strong enough." }
        val entities = paintDao.getAll()
        require(entities.size <= MAX_BACKUP_PAINTINGS) { "Too many paintings for one backup." }
        val preferences = settingsRepository.preferences.first()
        val exportedAt = timeProvider.now()
        val settingsJson = preferences.toBackupJson()
        val notebooks = BackupNotebookCodec.encode(notebookBackup())
        var skipped = 0
        // 解密、读图片、加密、落盘全是 IO —— 别在主线程上做。
        // 正文是**流着**写的：图片一个一个从文件里搬进备份 —— 备份多大都不占内存。
        withContext(Dispatchers.IO) {
            BackupCrypto.encryptTo(password, exportedAt, output) { sink ->
                val writer = BackupPayloadWriter(sink)
                writer.writeHeader(exportedAt, settingsJson, notebooks)
                for (entity in entities) {
                    val plainTitle = contentCrypto.decryptOrNull(entity.title)
                        ?: error("Cannot back up painting ${entity.id}: title could not be decrypted.")
                    val plainContent = contentCrypto.decryptOrNull(entity.contentJson)
                        ?: error("Cannot back up painting ${entity.id}: content could not be decrypted.")
                    val selection = BackupImageStore.selectImages(imagesDir, plainContent)
                    skipped += selection.missing
                    writer.writePainting(
                        BackupPainting(
                            id = entity.id,
                            title = plainTitle,
                            contentJson = plainContent,
                            strokeCount = entity.strokeCount,
                            createdAt = entity.createdAt,
                            updatedAt = entity.updatedAt,
                            notebookId = entity.notebookId,
                        ),
                        selection.files,
                    )
                }
                writer.finish()
            }
        }
        return BackupExport(skippedImages = skipped)
    }

    override suspend fun importBackupFrom(input: InputStream, password: String): Int {
        require(BackupPasswordPolicy.isStrong(password)) { "Backup password is not strong enough." }
        // 解密、读文件、写库全是 IO —— 别在主线程上做。
        return withContext(Dispatchers.IO) { importBackup(input, password) }
    }

    /**
     * 按格式分流导入。
     *
     * 密码格式（1.0.392 导出的那种）走流式：先解密到临时文件，再逐幅读进去。
     * 明文的老备份直接流着读。设备密钥加密的老格式必须整读 —— 那种格式没图片，体积小。
     */
    private suspend fun importBackup(input: InputStream, password: String): Int {
        val source = PushbackInputStream(input, BACKUP_PUSHBACK_BYTES)
        return when (BackupCrypto.detectFormat(source)) {
            BackupCrypto.FORMAT -> {
                val temp = File(cacheDir, "backup-import-${UUID.randomUUID()}.json")
                try {
                    temp.outputStream().use { BackupCrypto.decryptTo(source, password, it) }
                    readPayload(temp.inputStream())
                } finally {
                    temp.delete()
                }
            }
            ENCRYPTED_BACKUP_FORMAT -> {
                val root = JSONObject(source.readBytes().toString(Charsets.UTF_8))
                val plain = contentCrypto.decryptOrNull(root.getString("payload"))
                    ?: error("Encrypted backup payload could not be decrypted.")
                readPayload(ByteArrayInputStream(plain.toByteArray(Charsets.UTF_8)))
            }
            BACKUP_FORMAT -> readPayload(source)
            else -> error("Unsupported backup file.")
        }
    }

    /**
     * 读正文：一幅一幅来。
     *
     * 图片在读取器里就**一张一张**写回图片目录了 —— 画一入库就该看得见图。
     */
    private suspend fun readPayload(payload: InputStream): Int {
        var restored = 0
        var settings: JSONObject? = null
        var notebooks = NotebookBackup()
        payload.use { stream ->
            BackupPayloadReader.read(
                payload = stream,
                images = imageSink,
                onSettings = { settings = it },
                onNotebooks = { notebooks = BackupNotebookCodec.decode(it) },
                onPainting = { item ->
                    val painting = BackupPaintingCodec.decodeOne(item)
                    if (painting != null) {
                        check(restored < MAX_BACKUP_PAINTINGS) { "Backup contains too many paintings." }
                        paintDao.upsert(painting.toEntity())
                        restored++
                        if (restored % BACKUP_IMPORT_UPSERT_CHUNK_SIZE == 0) yield()
                    }
                },
            )
        }
        settings?.let { importSettings(it) }
        // 一等笔记库：老备份没这一段就是空段，不影响画作本身。
        runCatching { restoreNotebooks(notebooks) }
        return restored
    }

    /** 导入的一幅画落库前要重新加密 —— 备份里存的是明文。 */
    private fun BackupPainting.toEntity(): PaintDocumentEntity = PaintDocumentEntity(
        id = id,
        title = contentCrypto.encrypt(title),
        createdAt = createdAt,
        updatedAt = updatedAt,
        contentJson = contentCrypto.encrypt(contentJson),
        strokeCount = strokeCount,
        notebookId = notebookId,
    )

    /** 备份用的「笔记库」那一段：一等笔记库。 */
    private suspend fun notebookBackup(): NotebookBackup =
        NotebookBackup(notebooks = notebookDao.getNotebooks().map { it.asDomain() })

    /** 导入备份后把笔记库恢复回来。 */
    private suspend fun restoreNotebooks(section: NotebookBackup) {
        if (section.isEmpty) return
        notebookDao.upsertNotebooks(
            section.notebooks.map {
                NotebookEntity(
                    id = it.id,
                    name = it.name,
                    sortOrder = 0,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt,
                )
            },
        )
    }

    private suspend fun importSettings(settings: JSONObject) {
        settings.optString("language").toAppLanguageOrNull()?.let { settingsRepository.setLanguage(it) }
        if (settings.has("deletedRetentionDays")) {
            settingsRepository.setDeletedRetentionDays(settings.optInt("deletedRetentionDays", 30))
        }
        val accountName = settings.optString("localAccountName")
        val accountEmail = settings.optString("localAccountEmail")
        if (accountName.isNotBlank() || accountEmail.isNotBlank()) {
            settingsRepository.setLocalAccount(accountName, accountEmail)
        }
    }
}

private fun UserPreferences.toBackupJson(): JSONObject =
    JSONObject()
        .put("language", language.name)
        .put("deletedRetentionDays", deletedRetentionDays)
        .put("localAccountName", localAccountName)
        .put("localAccountEmail", localAccountEmail)

private fun String.toAppLanguageOrNull(): AppLanguage? =
    runCatching { AppLanguage.valueOf(this) }.getOrNull()

/** 名字类字段的清洗规则：去掉控制字符与斜杠、压掉连续空白、限长。 */
internal fun String.sanitizedOrganizationText(maxLength: Int = MAX_ORGANIZATION_NAME_LENGTH): String =
    filter { char -> !char.isISOControl() && char != '/' && char != '\\' }
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(maxLength.coerceAtLeast(0))

private const val ENCRYPTED_BACKUP_FORMAT = "onenotes.backup.encrypted"
private const val MAX_BACKUP_PAINTINGS = 5_000
/**
 * 读备份头时用的推回缓冲区。
 *
 * 信封的小字段在文件最前面，读取时要把载荷起点推回去接着读 ——
 * 缓冲区要装得下「信封头剩下的部分 + 一块 base64」。
 */
private const val BACKUP_PUSHBACK_BYTES = 32 * 1024
private const val BACKUP_IMPORT_UPSERT_CHUNK_SIZE = 250
private const val MAX_ORGANIZATION_NAME_LENGTH = 40
