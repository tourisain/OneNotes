package com.tourisain.onenotes.ui.reference

/**
 * Raw catalogue rows for the CET exam papers (fixed at build time).
 *
 * Row format: levelDir | session | setNo | setRange | stem | examFile | answerFile.
 * answerFile is empty when the upstream repo has no answer file for that set.
 *
 * Only the `cet*` named PDFs carry an extractable text layer; the Chinese-named
 * ones are scanned images and cannot be turned into text.
 */
internal object ReferenceCatalogData {
    val rows: List<String> = listOf(
        "六级真题|2025.12|1|1|cet6_2025_12_1|cet6_2025_12_1.pdf|cet6_2025_12_1_ans.pdf",
        "六级真题|2025.12|2|2|cet6_2025_12_2|cet6_2025_12_2.pdf|cet6_2025_12_2_ans.pdf",
        "六级真题|2025.12|3|3|cet6_2025_12_3|cet6_2025_12_3.pdf|cet6_2025_12_3_ans.pdf",
        "六级真题|2026.06|1|1|cet6_2026_06_1|cet6_2026_06_1.pdf|cet6_2026_06_1_ans.pdf",
        "六级真题|2026.06|2|2|cet6_2026_06_2|cet6_2026_06_2.pdf|cet6_2026_06_2_ans.pdf",
        "六级真题|2026.06|3|3|cet6_2026_06_3|cet6_2026_06_3.pdf|cet6_2026_06_3_ans.pdf",
        "四级真题|2020.07|1|1|cet4_2020_07_1|cet4_2020_07_1.pdf|cet4_2020_07_1_ans.pdf",
        "四级真题|2020.09|1|1|cet4_2020_09_1|cet4_2020_09_1.pdf|cet4_2020_09_1_ans.pdf",
        "四级真题|2020.09|2|2|cet4_2020_09_2|cet4_2020_09_2.pdf|cet4_2020_09_2_ans.pdf",
        "四级真题|2020.09|3|3|cet4_2020_09_3|cet4_2020_09_3.pdf|",
        "四级真题|2020.12|1|1|cet4_2020_12_1|cet4_2020_12_1.pdf|cet4_2020_12_1_ans.pdf",
        "四级真题|2020.12|2|2|cet4_2020_12_2|cet4_2020_12_2.pdf|cet4_2020_12_2_ans.pdf",
        "四级真题|2020.12|3|3|cet4_2020_12_3|cet4_2020_12_3.pdf|cet4_2020_12_3_ans.pdf",
        "四级真题|2021.06|1|1|cet4_2021_06_1|cet4_2021_06_1.pdf|cet4_2021_06_1_ans.pdf",
        "四级真题|2021.06|2|2|cet4_2021_06_2|cet4_2021_06_2.pdf|cet4_2021_06_2_ans.pdf",
        "四级真题|2021.06|3|3|cet4_2021_06_3|cet4_2021_06_3.pdf|cet4_2021_06_3_ans.pdf",
        "四级真题|2021.12|1|1|cet4_2021_12_1|cet4_2021_12_1.pdf|cet4_2021_12_1_ans.pdf",
        "四级真题|2021.12|2|2|cet4_2021_12_2|cet4_2021_12_2.pdf|cet4_2021_12_2_ans.pdf",
        "四级真题|2021.12|3|3|cet4_2021_12_3|cet4_2021_12_3.pdf|cet4_2021_12_3_ans.pdf",
        "四级真题|2022.06|1|1|cet4_2022_06_1|cet4_2022_06_1.pdf|cet4_2022_06_1_ans.pdf",
        "四级真题|2022.06|2|2|cet4_2022_06_2|cet4_2022_06_2.pdf|cet4_2022_06_2_ans.pdf",
        "四级真题|2022.06|3|3|cet4_2022_06_3|cet4_2022_06_3.pdf|cet4_2022_06_3_ans.pdf",
        "四级真题|2022.09|1|1|cet4_2022_09_1|cet4_2022_09_1.pdf|cet4_2022_09_1_ans.pdf",
        "四级真题|2022.09|2|2-3|cet4_2022_09_2-3|cet4_2022_09_2-3.pdf|cet4_2022_09_2-3_ans.pdf",
        "四级真题|2022.12|1|1|cet4_2022_12_1|cet4_2022_12_1.pdf|cet4_2022_12_1_ans.pdf",
        "四级真题|2022.12|2|2|cet4_2022_12_2|cet4_2022_12_2.pdf|cet4_2022_12_2_ans.pdf",
        "四级真题|2022.12|3|3|cet4_2022_12_3|cet4_2022_12_3.pdf|cet4_2022_12_3_ans.pdf",
        "四级真题|2023.03|1|1|cet4_2023_03_1|cet4_2023_03_1.pdf|cet4_2023_03_1_ans.pdf",
        "四级真题|2023.03|2|2-3|cet4_2023_03_2-3|cet4_2023_03_2-3.pdf|cet4_2023_03_2-3_ans.pdf",
        "四级真题|2023.06|1|1|cet4_2023_06_1|cet4_2023_06_1.pdf|cet4_2023_06_1_ans.pdf",
        "四级真题|2023.06|2|2|cet4_2023_06_2|cet4_2023_06_2.pdf|cet4_2023_06_2_ans.pdf",
        "四级真题|2023.06|3|3|cet4_2023_06_3|cet4_2023_06_3.pdf|cet4_2023_06_3_ans.pdf",
        "四级真题|2023.12|1|1|cet4_2023_12_1|cet4_2023_12_1.pdf|cet4_2023_12_1_ans.pdf",
        "四级真题|2023.12|2|2|cet4_2023_12_2|cet4_2023_12_2.pdf|cet4_2023_12_2_ans.pdf",
        "四级真题|2023.12|3|3|cet4_2023_12_3|cet4_2023_12_3.pdf|cet4_2023_12_3_ans.pdf",
        "四级真题|2024.06|1|1|cet4_2024_06_1|cet4_2024_06_1.pdf|cet4_2024_06_1_ans.pdf",
        "四级真题|2024.06|2|2|cet4_2024_06_2|cet4_2024_06_2.pdf|cet4_2024_06_2_ans.pdf",
        "四级真题|2024.06|3|3|cet4_2024_06_3|cet4_2024_06_3.pdf|cet4_2024_06_3_ans.pdf",
        "四级真题|2024.12|1|1|cet4_2024_12_1|cet4_2024_12_1.pdf|cet4_2024_12_1_ans.pdf",
        "四级真题|2024.12|2|2|cet4_2024_12_2|cet4_2024_12_2.pdf|cet4_2024_12_2_ans.pdf",
        "四级真题|2024.12|3|3|cet4_2024_12_3|cet4_2024_12_3.pdf|cet4_2024_12_3_ans.pdf",
        "四级真题|2025.06|1|1|cet4_2025_06_1|cet4_2025_06_1.pdf|cet4_2025_06_1_ans.pdf",
        "四级真题|2025.06|2|2|cet4_2025_06_2|cet4_2025_06_2.pdf|cet4_2025_06_2_ans.pdf",
        "四级真题|2025.06|3|3|cet4_2025_06_3|cet4_2025_06_3.pdf|cet4_2025_06_3_ans.pdf",
        "四级真题|2025.12|1|1|cet4_2025_12_1|cet4_2025_12_1.pdf|cet4_2025_12_1_ans.pdf",
        "四级真题|2025.12|2|2|cet4_2025_12_2|cet4_2025_12_2.pdf|cet4_2025_12_2_ans.pdf",
        "四级真题|2025.12|3|3|cet4_2025_12_3|cet4_2025_12_3.pdf|cet4_2025_12_3_ans.pdf",
        "四级真题|2026.06|1|1|cet4_2026_06_1|cet4_2026_06_1.pdf|",
        "四级真题|2026.06|2|2|cet4_2026_06_2|cet4_2026_06_2.pdf|",
        "四级真题|2026.06|3|3|cet4_2026_06_3|cet4_2026_06_3.pdf|",
    )

    /**
     * Multi-language learning material rows (fixed at build time).
     *
     * Row format: id | lang | repo | branch | path | title | format(text/html).
     *
     * Every path was checked against the upstream repository; the app only
     * downloads them at runtime and never ships the content itself.
     */
    val docRows: List<String> = listOf(
        "fr-imparfait|fr|Chenbao2021/French|main|Grammaire/002_Imparfait et Passé composé.md|Imparfait et passé composé|text",
        "fr-subjonctif|fr|Chenbao2021/French|main|Grammaire/006_Le subjonctif présent.md|Le subjonctif présent|text",
        "fr-cod-coi|fr|Chenbao2021/French|main|Grammaire/009_ COD COI.md|COD et COI|text",
        "de-nomen|de|Schluckauf-weg/DeutscheGrammatik.github.io|main|docs/名词/名词.md|名词|text",
        "de-unregelmaessige-verben|de|Schluckauf-weg/DeutscheGrammatik.github.io|main|docs/动词/不规则动词.md|不规则动词|text",
        "de-beispielsatz|de|Schluckauf-weg/DeutscheGrammatik.github.io|main|docs/学习资源/实用例句.md|实用例句|text",
        "ja-verb|ja|pizzamx/jpgramma|master|verbs.html|动词的角色|html",
        "ja-particle|ja|pizzamx/jpgramma|master|particlesintro.html|助词入门|html",
        "ja-adjective|ja|pizzamx/jpgramma|master|adjectives.html|形容词|html",
        "ko-cando|ko|tristcoil/hanabira.org|main|frontend-next/content/markdown_grammar_korean/(으)ㄹ_수_있다_[(eu)l_su_itda]_(Can_do).md|Can do (으)ㄹ 수 있다)|text",
        "ko-make|ko|tristcoil/hanabira.org|main|frontend-next/content/markdown_grammar_korean/~게_하다_[ge_hada]_(Make).md|Make (~게 하다)|text",
        "ko-like|ko|tristcoil/hanabira.org|main|frontend-next/content/markdown_grammar_korean/처럼_[cheoreom]_(Like,_as).md|Like, as (처럼)|text",
        "es-grammar|es|cansadadeserfeliz/grammar|master|index.html|Gramática del español|html",
        "es-tense|es|cansadadeserfeliz/grammar|master|verb-tenses.html|Verb tenses|html",
        "es-article|es|cansadadeserfeliz/grammar|master|articles.html|Articles (Spanish vs English)|html",
    )
}
