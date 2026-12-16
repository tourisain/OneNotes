package com.tourisain.onenotes.ui.reference

/**
 * 资料中心的内置目录。
 *
 * **只放元数据**（考次、套号、文件名、来源链接），不放任何正文 ——
 * 真题与答案、多语种资料的正文一律运行时从网络下载，应用不分发受版权保护的内容。
 *
 * 目录数据在构建期固定（[ReferenceCatalogData]）：源仓库有 2013–2026 共 55 个考次，
 * 但只有 `cet*` 命名的那批 PDF 带文字层、能提取出文字；中文名的那批
 * （如 `2025.06四级真题第1套.pdf`）是扫描图片版，没有文字层，提取不出文字，所以不进目录。
 */

/** 级别。 */
enum class ReferenceLevel(
    /** 仓库里的目录名（中文，拼 URL 时要编码）。 */
    val dirName: String,
    /** 文件名前缀（纯 ASCII）。 */
    val code: String,
) {
    /** 大学英语四级。 */
    Cet4("四级真题", "cet4"),

    /** 大学英语六级。 */
    Cet6("六级真题", "cet6"),
}

/** 仓库里的两个目录。 */
enum class ReferenceFolder(val dirName: String) {
    /** 真题 PDF。 */
    Exam("真题PDF"),

    /** 答案解析。 */
    Answer("答案解析"),
}

/**
 * 资料条目：真题（PDF）或多语种学习资料（文本 / HTML）。
 *
 * 两种条目共用一套下载、状态与导入流程，所以在这里收敛成一个父类型。
 */
sealed interface ReferenceEntry {
    /** 条目在目录里的唯一标识（状态表用它做 key）。 */
    val id: String

    /** 来源仓库链接（给人看）。 */
    val sourceUrl: String

    /** 仓库内路径（给人看）。 */
    val sourcePath: String
}

/**
 * 一条考次条目。
 *
 * @param level 级别。
 * @param session 考次，如 `2025.06`。
 * @param setNo 起始套号；合并套时是第一个（如 2）。
 * @param lastSetNo 结束套号；合并套时大于 [setNo]（如 3），单套时等于 [setNo]。
 * @param examFileName 真题 PDF 文件名（纯 ASCII，拼 raw URL 时不用再编码）。
 * @param answerFileName 答案 PDF 文件名；null 表示这份考次没有文字层答案。
 * @param sourceUrl 来源仓库链接。
 * @param sourcePath 仓库内的路径（给人看的）。
 */
data class ReferenceExamItem(
    val level: ReferenceLevel,
    val session: String,
    val setNo: Int,
    val lastSetNo: Int,
    val examFileName: String,
    val answerFileName: String?,
    override val sourceUrl: String,
    override val sourcePath: String,
) : ReferenceEntry {
    /**
     * 条目在目录里的唯一标识（状态表用它做 key）。
     *
     * 用真题文件的主干名：仓库里文件名唯一，合并套的 `-2-3` 也不会跟别的条目撞。
     */
    override val id: String get() = examFileName.removeSuffix(".pdf")
}

/** 多语种资料的语种。标题用语言自称 —— 各语言都这么叫自己最自然。 */
enum class ReferenceLanguage(
    /** 代码（两字母）。 */
    val code: String,
    /** 语言自称（分组标题用）。 */
    val nativeName: String,
) {
    /** 法语。 */
    French("fr", "Français"),

    /** 德语。 */
    German("de", "Deutsch"),

    /** 韩语。 */
    Korean("ko", "한국어"),

    /** 日语。 */
    Japanese("ja", "日本語"),

    /** 西班牙语。 */
    Spanish("es", "Español"),
}

/** 多语种资料的文件格式。 */
enum class ReferenceDocFormat {
    /** 纯文本 / Markdown。 */
    Text,

    /** HTML 页面。 */
    Html,
}

/**
 * 一条多语种学习资料。
 *
 * @param id 唯一标识（状态表用它做 key）。
 * @param language 语种。
 * @param title 文档标题（原文）。
 * @param repo 仓库，`owner/name`。
 * @param branch 分支。
 * @param path 仓库内路径（未编码，下载时按段编码）。
 * @param format 文件格式。
 */
data class ReferenceDocItem(
    override val id: String,
    val language: ReferenceLanguage,
    val title: String,
    val repo: String,
    val branch: String,
    val path: String,
    val format: ReferenceDocFormat,
) : ReferenceEntry {
    override val sourceUrl: String get() = "https://github.com/$repo"

    override val sourcePath: String get() = path
}

/**
 * 内置目录与 raw 地址拼装。
 *
 * 目录是纯数据，解析与 URL 拼装都是纯函数，都能直接单测。
 */
object ReferenceCatalog {
    /** raw 内容前缀。 */
    const val RAW_BASE = "https://raw.githubusercontent.com/0609x/CET46-Resources/main/"

    /** raw 内容主机（拼多语种资料地址时用）。 */
    const val RAW_HOST = "https://raw.githubusercontent.com"

    /**
     * 代理前缀型节点：前缀 + 源站地址就是它的下载链接。
     *
     * 收录标准：实测取到的**内容与源站完全一致**（比 sha256，不只比字节数）。
     * 返回 HTML 错误页（200 但内容不对）的节点一律不要。
     */
    val PROXY_PREFIXES = listOf(
        "https://ghproxy.imciel.com/",
        "https://gh-proxy.com/",
        "https://ghfast.top/",
    )

    /**
     * CDN 型节点（jsDelivr 系）：地址形状不同，要拼成 `gh/owner/repo@branch/path`。
     *
     * 这是正经 CDN（不是代理），大陆可达性比代理型好，优先用。
     */
    val CDN_HOSTS = listOf(
        "https://fastly.jsdelivr.net",
        "https://gcore.jsdelivr.net",
        "https://testingcf.jsdelivr.net",
    )

    /** 来源仓库（非官方整理项目）。 */
    const val REPO_URL = "https://github.com/0609x/CET46-Resources"

    /**
     * 内置目录：来自构建期固定的目录数据。
     *
     * 按「级别 → 考次 → 套号」排好，页面直接按这个顺序分组显示。
     */
    val items: List<ReferenceExamItem> = parseRows(ReferenceCatalogData.rows)
        .sortedWith(
            compareBy<ReferenceExamItem> { it.level.ordinal }
                .thenBy { it.session }
                .thenBy { it.setNo },
        )

    /**
     * 多语种学习资料目录。
     *
     * 按「语种」分组显示，组内按标题排。
     */
    val docItems: List<ReferenceDocItem> = parseDocRows(ReferenceCatalogData.docRows)
        .sortedWith(compareBy<ReferenceDocItem> { it.language.ordinal }.thenBy { it.title })

    /**
     * 把目录数据行解析成条目。
     *
     * 行格式：`级别目录 | 考次 | 套号 | 套号区间 | stem | 真题文件名 | 答案文件名`。
     * - 答案文件名为空表示这份考次没有文字层答案。
     * - 套号区间 `2-3` 表示这一份 PDF 里含第 2、3 套。
     *
     * 纯函数：数据是构建期常量，解析出错直接抛（单测会挡住）。
     */
    fun parseRows(rows: List<String>): List<ReferenceExamItem> = rows.map { parseRow(it) }

    private fun parseRow(row: String): ReferenceExamItem {
        val parts = row.split('|')
        require(parts.size == 7) { "目录行必须是 7 段：$row" }
        val level = requireNotNull(ReferenceLevel.entries.firstOrNull { it.dirName == parts[0] }) {
            "未知级别目录：${parts[0]}"
        }
        val session = parts[1]
        val setNo = parts[2].toInt()
        val setRange = parts[3]
        val stem = parts[4]
        val examFileName = parts[5]
        val answerFileName: String? = parts[6].ifEmpty { null }
        // 套号区间：2-3 表示这一份含第 2、3 套。
        val lastSetNo = setRange.substringAfter('-', setRange).toInt()
        require(setRange.substringBefore('-') == setNo.toString()) { "套号与套号区间对不上：$row" }
        require(stem == examFileName.removeSuffix(".pdf")) { "文件名与主干名对不上：$row" }
        return ReferenceExamItem(
            level = level,
            session = session,
            setNo = setNo,
            lastSetNo = lastSetNo,
            examFileName = examFileName,
            answerFileName = answerFileName,
            sourceUrl = REPO_URL,
            sourcePath = "${level.dirName}/$session/${ReferenceFolder.Exam.dirName}/$examFileName",
        )
    }

    /**
     * 把多语种资料的目录行解析成条目。
     *
     * 行格式：`id | 语种码 | 仓库 | 分支 | 仓库内路径 | 标题 | 格式`。
     *
     * 纯函数：数据是构建期常量，解析出错直接抛（单测会挡住）。
     */
    fun parseDocRows(rows: List<String>): List<ReferenceDocItem> = rows.map { row ->
        val parts = row.split('|')
        require(parts.size == 7) { "多语种资料行必须是 7 段：$row" }
        val language = requireNotNull(ReferenceLanguage.entries.firstOrNull { it.code == parts[1] }) {
            "未知语种：${parts[1]}"
        }
        val format = when (parts[6]) {
            "text" -> ReferenceDocFormat.Text
            "html" -> ReferenceDocFormat.Html
            else -> throw IllegalArgumentException("未知格式：${parts[6]}")
        }
        ReferenceDocItem(
            id = parts[0],
            language = language,
            title = parts[5],
            repo = parts[2],
            branch = parts[3],
            path = parts[4],
            format = format,
        )
    }

    /**
     * 拼一条 raw 下载地址。
     *
     * 仓库里的目录名是中文，必须按 RFC 3986 百分号编码；文件名是纯 ASCII，不用编码。
     */
    fun rawUrl(
        level: ReferenceLevel,
        session: String,
        folder: ReferenceFolder,
        fileName: String,
    ): String = RAW_BASE + listOf(level.dirName, session, folder.dirName, fileName)
        .joinToString("/") { encodePathSegment(it) }

    /** 真题下载地址。 */
    fun examUrl(item: ReferenceExamItem): String =
        rawUrl(item.level, item.session, ReferenceFolder.Exam, item.examFileName)

    /**
     * 下载候选地址：源站 + 各个节点。
     *
     * 纯函数：调用方并发试，谁先拿到用谁 —— 只要有一个节点通就能下下来。
     */
    fun candidateUrls(url: String): List<String> =
        listOf(url) +
            CDN_HOSTS.map { "$it/gh/${cdnPath(url)}" } +
            PROXY_PREFIXES.map { it + url }

    /**
     * 源站 raw 地址 → CDN 路径：`owner/repo/branch/path` → `owner/repo@branch/path`。
     *
     * 纯函数：拼不出仓库结构时原样返回，让调用方那边的节点直接失败即可。
     */
    fun cdnPath(origin: String): String {
        val rest = origin.removePrefix("$RAW_HOST/")
        val ownerEnd = rest.indexOf('/')
        if (ownerEnd < 0) return rest
        val branchStart = rest.indexOf('/', ownerEnd + 1)
        if (branchStart < 0) return rest
        return rest.substring(0, branchStart) + "@" + rest.substring(branchStart + 1)
    }

    /**
     * 答案下载地址。
     *
     * 这条考次没有答案文件时返回 null —— 调用方要能安全回退（只导入真题）。
     */
    fun answerUrl(item: ReferenceExamItem): String? = item.answerFileName?.let { name ->
        rawUrl(item.level, item.session, ReferenceFolder.Answer, name)
    }

    /** 多语种资料的下载地址（路径按段编码）。 */
    fun docUrl(item: ReferenceDocItem): String =
        "$RAW_HOST/${item.repo}/${item.branch}/" +
            item.path.split('/').joinToString("/") { encodePathSegment(it) }

    /** RFC 3986 的非保留字符，其余一律百分号编码。 */
    private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    /** 十六进制表（不用 String.format：那个会跟着系统语言走，阿拉伯语环境下会吐非 ASCII 数字）。 */
    private const val HEX_DIGITS = "0123456789ABCDEF"

    /**
     * 把一个路径段编码成 percent-encoded 形式。
     *
     * 按 UTF-8 逐字节编码：中文目录名会被编码成 `%E5%9B%9B` 这样的形式，
     * 而 `2025.06`、`cet4_2025_06_1.pdf` 这类 ASCII 段原样保留（`.` `_` `-` 都是非保留字符）。
     */
    fun encodePathSegment(segment: String): String {
        val out = StringBuilder(segment.length)
        for (byte in segment.toByteArray(Charsets.UTF_8)) {
            val value = byte.toInt() and 0xFF
            val char = value.toChar()
            if (value < 0x80 && char in UNRESERVED) {
                out.append(char)
            } else {
                out.append('%')
                    .append(HEX_DIGITS[(value shr 4) and 0xF])
                    .append(HEX_DIGITS[value and 0xF])
            }
        }
        return out.toString()
    }
}
