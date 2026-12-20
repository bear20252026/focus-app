package com.focus.app.domain.usecase

import com.focus.app.domain.model.Lang
import com.focus.app.domain.model.Quote

/**
 * 本地化引言目录（#13 §1.7 / WO-4）：纯 Kotlin，不导入 android / androidx.compose。
 *
 * - 中文（ZH）与英文（EN）各一套独立条目；按当前 [Lang] 返回对应引言；
 * - 正文 / 署名在类加载期一次性折叠为不可变 [Quote]，Composition 中零解析、零正则；
 * - 索引推进为纯函数：lastShown + 1 对当前语种条数取模回绕。
 */
object QuoteCatalog {

    private fun q(text: String, author: String, work: String) =
        Quote(text.replace(" / ", "\n"), "— $author, $work")

    /** 中文引言集（古典诗词 / 名言，公有领域）。 */
    private val zh: List<Quote> = listOf(
        q("路漫漫其修远兮 / 吾将上下而求索", "屈原", "离骚"),
        q("不积跬步，无以至千里； / 不积小流，无以成江海", "荀子", "劝学"),
        q("锲而舍之，朽木不折； / 锲而不舍，金石可镂", "荀子", "劝学"),
        q("天行健，君子以自强不息", "《周易》", "乾卦"),
        q("博学之，审问之，慎思之， / 明辨之，笃行之", "《礼记》", "中庸"),
        q("千里之行，始于足下", "老子", "道德经"),
        q("合抱之木，生于毫末； / 九层之台，起于累土", "老子", "道德经"),
        q("工欲善其事，必先利其器", "孔子", "论语"),
        q("学而不思则罔， / 思而不学则殆", "孔子", "论语"),
        q("知者不惑，仁者不忧， / 勇者不惧", "孔子", "论语"),
        q("勿以恶小而为之， / 勿以善小而不为", "刘备", "遗诏敕刘禅"),
        q("宝剑锋从磨砺出， / 梅花香自苦寒来", "《警世贤文》", "勤奋篇"),
        q("千淘万漉虽辛苦， / 吹尽狂沙始到金", "刘禹锡", "浪淘沙"),
        q("长风破浪会有时， / 直挂云帆济沧海", "李白", "行路难"),
        q("会当凌绝顶， / 一览众山小", "杜甫", "望岳"),
        q("读书破万卷， / 下笔如有神", "杜甫", "奉赠韦左丞丈二十二韵"),
        q("山重水复疑无路， / 柳暗花明又一村", "陆游", "游山西村"),
        q("纸上得来终觉浅， / 绝知此事要躬行", "陆游", "冬夜读书示子聿"),
        q("问渠那得清如许， / 为有源头活水来", "朱熹", "观书有感"),
        q("少年易老学难成， / 一寸光阴不可轻", "朱熹", "劝学诗"),
        q("业精于勤，荒于嬉； / 行成于思，毁于随", "韩愈", "进学解"),
        q("黑发不知勤学早， / 白首方悔读书迟", "颜真卿", "劝学诗"),
        q("博观而约取， / 厚积而薄发", "苏轼", "稼说送张琥"),
        q("古之立大事者，不惟有超世之才， / 亦必有坚忍不拔之志", "苏轼", "晁错论"),
    )

    /** 英文引言集（公有领域原句，素材：原 QuotesEn 库精选）。 */
    private val en: List<Quote> = listOf(
        q("If you can fill the unforgiving minute / With sixty seconds' worth of distance run", "Rudyard Kipling", "If—"),
        q("Hope is the thing with feathers / That perches in the soul.", "Emily Dickinson", "“Hope” is the thing with feathers"),
        q("I am the master of my fate, / I am the captain of my soul.", "William Ernest Henley", "Invictus"),
        q("I took the one less traveled by, / And that has made all the difference.", "Robert Frost", "The Road Not Taken"),
        q("To strive, to seek, to find, and not to yield.", "Alfred, Lord Tennyson", "Ulysses"),
        q("Still achieving, still pursuing, / Learn to labor and to wait.", "Henry Wadsworth Longfellow", "A Psalm of Life"),
        q("If Winter comes, can Spring be far behind?", "Percy Bysshe Shelley", "Ode to the West Wind"),
        q("Tyger Tyger, burning bright, / In the forests of the night.", "William Blake", "The Tyger"),
        q("A thing of beauty is a joy for ever.", "John Keats", "Endymion"),
        q("And then my heart with pleasure fills, / And dances with the daffodils.", "William Wordsworth", "I Wandered Lonely as a Cloud"),
        q("I will arise and go now, and go to Innisfree.", "William Butler Yeats", "The Lake Isle of Innisfree"),
        q("I think that I shall never see / A poem lovely as a tree.", "Joyce Kilmer", "Trees"),
        q("Nothing is so beautiful as Spring—", "Gerard Manley Hopkins", "Spring"),
        q("Nature never did betray / The heart that loved her.", "William Wordsworth", "Tintern Abbey"),
        q("Come forth into the light of things, / Let Nature be your teacher.", "William Wordsworth", "The Tables Turned"),
        q("The woods are lovely, dark and deep, / But I have promises to keep.", "Robert Frost", "Stopping by Woods on a Snowy Evening"),
        q("What is this life if, full of care, / We have no time to stand and stare.", "W. H. Davies", "Leisure"),
        q("This above all: to thine own self be true.", "William Shakespeare", "Hamlet"),
        q("We few, we happy few, we band of brothers.", "William Shakespeare", "Henry V"),
        q("A man can be destroyed but not defeated.", "Ernest Hemingway", "The Old Man and the Sea"),
        q("He who kisses the joy as it flies / Lives in eternity's sun rise.", "William Blake", "Eternity"),
        q("If you can meet with Triumph and Disaster / And treat those two impostors just the same.", "Rudyard Kipling", "If—"),
        q("Two roads diverged in a yellow wood.", "Robert Frost", "The Road Not Taken"),
        q("Made weak by time and fate, but strong in will.", "Alfred, Lord Tennyson", "Ulysses"),
    )

    /** 按语言返回引言；[Lang.SYSTEM] 回退中文。 */
    fun quotes(lang: Lang): List<Quote> = when (lang) {
        Lang.EN -> en
        Lang.ZH, Lang.SYSTEM -> zh
    }

    /** 条目数（按语言）。 */
    fun count(lang: Lang): Int = quotes(lang).size

    /** 冷启动推进：lastShown 为上一次展示下标（首启 -1），+1 后对条数取模回绕。 */
    fun nextIndex(lastShown: Int, lang: Lang): Int =
        Math.floorMod(lastShown + 1, quotes(lang).size)
}
