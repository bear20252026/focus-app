package com.focus.app.core

/**
 * R27：仪表板引言库——100 句公有领域英文原句（素材：quotes_en_only.md，编号 001–100 原序）。
 *
 * 性能约定（用户 R27 要求）：
 * - 三条原始字段（正文 / 作者 / 篇名）声明为编译期常量字符串，只在类加载时做一次
 *   " / " → 换行 的折叠与署名拼接，产出不可变 [items]；Composition 中零字符串解析、零正则、
 *   零重建，引言卡只读 `Quote.text` / `Quote.byline`。
 * - 不引入任何第三方库；文本换行交给 Text 自动换行。
 */
data class Quote(val text: String, val byline: String)

object QuotesEn {
    /** 原始素材三元组：text（含 " / " 诗句分隔符）、author、work。 */
    private val RAW: List<Triple<String, String, String>> = listOf(
        Triple("If you can fill the unforgiving minute / With sixty seconds' worth of distance run", "Rudyard Kipling", "If—"),
        Triple("Hope is the thing with feathers / That perches in the soul.", "Emily Dickinson", "“Hope” is the thing with feathers"),
        Triple("I am the master of my fate, / I am the captain of my soul.", "William Ernest Henley", "Invictus"),
        Triple("I took the one less traveled by, / And that has made all the difference.", "Robert Frost", "The Road Not Taken"),
        Triple("To strive, to seek, to find, and not to yield.", "Alfred, Lord Tennyson", "Ulysses"),
        Triple("Still achieving, still pursuing, / Learn to labor and to wait.", "Henry Wadsworth Longfellow", "A Psalm of Life"),
        Triple("We never know how high we are / Till we are called to rise.", "Emily Dickinson", "We never know how high we are"),
        Triple("Forever is composed of Nows—", "Emily Dickinson", "Forever is composed of nows"),
        Triple("I dwell in Possibility— / A fairer House than Prose—", "Emily Dickinson", "I dwell in Possibility"),
        Triple("If Winter comes, can Spring be far behind?", "Percy Bysshe Shelley", "Ode to the West Wind"),
        Triple("Hail to thee, blithe Spirit! / Bird thou never wert.", "Percy Bysshe Shelley", "To a Skylark"),
        Triple("Tyger Tyger, burning bright, / In the forests of the night.", "William Blake", "The Tyger"),
        Triple("To see a World in a Grain of Sand / And a Heaven in a Wild Flower", "William Blake", "Auguries of Innocence"),
        Triple("The ship has weather'd every rack, / the prize we sought is won.", "Walt Whitman", "O Captain! My Captain!"),
        Triple("I am large, I contain multitudes.", "Walt Whitman", "Song of Myself"),
        Triple("That the powerful play goes on, / and you may contribute a verse.", "Walt Whitman", "O Me! O Life!"),
        Triple("The heights by great men reached and kept / Were not attained by sudden flight.", "Henry Wadsworth Longfellow", "The Ladder of St. Augustine"),
        Triple("A thing of beauty is a joy for ever.", "John Keats", "Endymion"),
        Triple("A host, of golden daffodils; / Fluttering and dancing in the breeze.", "William Wordsworth", "I Wandered Lonely as a Cloud"),
        Triple("And then my heart with pleasure fills, / And dances with the daffodils.", "William Wordsworth", "I Wandered Lonely as a Cloud"),
        Triple("My heart leaps up when I behold / A rainbow in the sky.", "William Wordsworth", "My Heart Leaps Up"),
        Triple("Season of mists and mellow fruitfulness, / Close bosom-friend of the maturing sun.", "John Keats", "To Autumn"),
        Triple("Think not of them, thou hast thy music too.", "John Keats", "To Autumn"),
        Triple("I will arise and go now, and go to Innisfree.", "William Butler Yeats", "The Lake Isle of Innisfree"),
        Triple("And I shall have some peace there, / for peace comes dropping slow.", "William Butler Yeats", "The Lake Isle of Innisfree"),
        Triple("I think that I shall never see / A poem lovely as a tree.", "Joyce Kilmer", "Trees"),
        Triple("Loveliest of trees, the cherry now / Is hung with bloom along the bough.", "A. E. Housman", "Loveliest of Trees, the Cherry Now"),
        Triple("About the woodlands I will go / To see the cherry hung with snow.", "A. E. Housman", "Loveliest of Trees, the Cherry Now"),
        Triple("Nothing is so beautiful as Spring—", "Gerard Manley Hopkins", "Spring"),
        Triple("We will grieve not, rather find / Strength in what remains behind.", "William Wordsworth", "Ode: Intimations of Immortality"),
        Triple("Nature never did betray / The heart that loved her.", "William Wordsworth", "Tintern Abbey"),
        Triple("Come forth into the light of things, / Let Nature be your teacher.", "William Wordsworth", "The Tables Turned"),
        Triple("Earth has not anything to show more fair.", "William Wordsworth", "Composed upon Westminster Bridge"),
        Triple("Bright star, would I were stedfast as thou art—", "John Keats", "Bright Star"),
        Triple("Beauty is truth, truth beauty,—that is all / Ye know on earth, and all ye need to know.", "John Keats", "Ode on a Grecian Urn"),
        Triple("I make a sudden sally / And sparkle out among the fern.", "Alfred, Lord Tennyson", "The Brook"),
        Triple("She walks in beauty, like the night / Of cloudless climes and starry skies.", "George Gordon Byron", "She Walks in Beauty"),
        Triple("The smiles that win, the tints that glow, / But tell of days in goodness spent.", "George Gordon Byron", "She Walks in Beauty"),
        Triple("How do I love thee? Let me count the ways.", "Elizabeth Barrett Browning", "How Do I Love Thee?"),
        Triple("I love thee with the breath, / Smiles, tears, of all my life!", "Elizabeth Barrett Browning", "How Do I Love Thee?"),
        Triple("Shall I compare thee to a summer's day? / Thou art more lovely and more temperate.", "William Shakespeare", "Sonnet 18"),
        Triple("So long as men can breathe or eyes can see, / So long lives this, and this gives life to thee.", "William Shakespeare", "Sonnet 18"),
        Triple("Love is not love / Which alters when it alteration finds.", "William Shakespeare", "Sonnet 116"),
        Triple("O my Luve is like a red, red rose / That's newly sprung in June.", "Robert Burns", "A Red, Red Rose"),
        Triple("And I will luve thee still, my dear, / Till a' the seas gang dry.", "Robert Burns", "A Red, Red Rose"),
        Triple("Nothing in the world is single; / All things by a law divine / In one spirit meet and mingle.", "Percy Bysshe Shelley", "Love's Philosophy"),
        Triple("I arise from dreams of thee / In the first sweet sleep of night.", "Percy Bysshe Shelley", "The Indian Serenade"),
        Triple("The gray sea and the long black land; / And the yellow half-moon large and low.", "Robert Browning", "Meeting at Night"),
        Triple("We loved with a love that was more than love.", "Edgar Allan Poe", "Annabel Lee"),
        Triple("Our two souls therefore, which are one, / …endure not yet / A breach, but an expansion.", "John Donne", "A Valediction: Forbidding Mourning"),
        Triple("My face in thine eye, thine in mine appears.", "John Donne", "The Good-Morrow"),
        Triple("My heart is gladder than all these / Because my love is come to me.", "Christina Rossetti", "A Birthday"),
        Triple("The woods are lovely, dark and deep, / But I have promises to keep.", "Robert Frost", "Stopping by Woods on a Snowy Evening"),
        Triple("What is this life if, full of care, / We have no time to stand and stare.", "W. H. Davies", "Leisure"),
        Triple("No time to stand beneath the boughs / And stare as long as sheep or cows.", "W. H. Davies", "Leisure"),
        Triple("The world is too much with us; late and soon, / Getting and spending, we lay waste our powers.", "William Wordsworth", "The World Is Too Much with Us"),
        Triple("A Light exists in Spring / Not present on the Year / At any other period.", "Emily Dickinson", "A Light Exists in Spring"),
        Triple("I'm Nobody! Who are you? / Are you—Nobody—too?", "Emily Dickinson", "I'm Nobody! Who are you?"),
        Triple("I believe a leaf of grass is no less than the journey-work of the stars.", "Walt Whitman", "Song of Myself"),
        Triple("Should auld acquaintance be forgot, / And never brought to mind?", "Robert Burns", "Auld Lang Syne"),
        Triple("Oh, I do think it the pleasantest thing / Ever a child can do!", "Robert Louis Stevenson", "The Swing"),
        Triple("Love, all alike, no season knows nor clime, / Nor hours, days, months, which are the rags of time.", "John Donne", "The Sun Rising"),
        Triple("Tell me not, in mournful numbers, / Life is but an empty dream!", "Henry Wadsworth Longfellow", "A Psalm of Life"),
        Triple("Life is real! Life is earnest! / And the grave is not its goal.", "Henry Wadsworth Longfellow", "A Psalm of Life"),
        Triple("The day is done, and the darkness / Falls from the wings of Night.", "Henry Wadsworth Longfellow", "The Day Is Done"),
        Triple("The world is so full of a number of things, / I'm sure we should all be as happy as kings.", "Robert Louis Stevenson", "Happy Thought"),
        Triple("But clouds that sail across the sky / Are prettier far than these.", "Christina Rossetti", "The Rainbow"),
        Triple("Life has loveliness to sell, / All beautiful and splendid things.", "Sara Teasdale", "Barter"),
        Triple("This above all: to thine own self be true.", "William Shakespeare", "Hamlet"),
        Triple("We few, we happy few, we band of brothers.", "William Shakespeare", "Henry V"),
        Triple("There is a tide in the affairs of men, / Which, taken at the flood, leads on to fortune.", "William Shakespeare", "Julius Caesar"),
        Triple("For thy sweet love remembered such wealth brings / That then I scorn to change my state with kings.", "William Shakespeare", "Sonnet 29"),
        Triple("So shines a good deed in a naughty world.", "William Shakespeare", "The Merchant of Venice"),
        Triple("Each morning sees some task begin, / Each evening sees it close.", "Henry Wadsworth Longfellow", "The Village Blacksmith"),
        Triple("Courage is the price that life exacts for granting peace.", "Amelia Earhart", "Courage"),
        Triple("A man can be destroyed but not defeated.", "Ernest Hemingway", "The Old Man and the Sea"),
        Triple("Give me your tired, your poor, / Your huddled masses yearning to breathe free.", "Emma Lazarus", "The New Colossus"),
        Triple("I will not cease from Mental Fight, / Nor shall my Sword sleep in my hand.", "William Blake", "Jerusalem"),
        Triple("He who kisses the joy as it flies / Lives in eternity's sun rise.", "William Blake", "Eternity"),
        Triple("If you can meet with Triumph and Disaster / And treat those two impostors just the same.", "Rudyard Kipling", "If—"),
        Triple("If you can keep your head when all about you / Are losing theirs and blaming it on you.", "Rudyard Kipling", "If—"),
        Triple("I thank whatever gods may be / For my unconquerable soul.", "William Ernest Henley", "Invictus"),
        Triple("Two roads diverged in a yellow wood.", "Robert Frost", "The Road Not Taken"),
        Triple("Made weak by time and fate, but strong in will.", "Alfred, Lord Tennyson", "Ulysses"),
        Triple("Busy old fool, unruly sun, / Why dost thou thus… call on us?", "John Donne", "The Sun Rising"),
        Triple("The sun descending in the west, / The evening star does shine.", "William Blake", "Night"),
        Triple("Swiftly walk o'er the western wave, / Spirit of Night!", "Percy Bysshe Shelley", "To Night"),
        Triple("A wind came up out of the sea, / And said, \"O mists, make room for me.\"", "Henry Wadsworth Longfellow", "Daybreak"),
        Triple("What is pink? a rose is pink / By the fountain's brink.", "Christina Rossetti", "What Is Pink?"),
        Triple("I'll tell you how the Sun rose— / A Ribbon at a time—", "Emily Dickinson", "I'll tell you how the Sun rose"),
        Triple("The Moon was but a Chin of Gold / A Night or two ago—", "Emily Dickinson", "The Moon was but a Chin of Gold"),
        Triple("Thou fair-hair'd angel of the evening, / …light / Thy bright torch of love.", "William Blake", "To the Evening Star"),
        Triple("Twinkle, twinkle, little star, / How I wonder what you are!", "Jane Taylor", "The Star"),
        Triple("But when the leaves hang trembling, / The wind is passing through.", "Christina Rossetti", "Who Has Seen the Wind?"),
        Triple("I heard the trailing garments of the Night / Sweep through her marble halls!", "Henry Wadsworth Longfellow", "Hymn to the Night"),
        Triple("It is a beauteous evening, calm and free.", "William Wordsworth", "It Is a Beauteous Evening, Calm and Free"),
        Triple("The Sun just touched the Morning; / The Morning, happy thing.", "Emily Dickinson", "The Sun just touched the Morning"),
        Triple("Every leaf speaks bliss to me / Fluttering from the autumn tree.", "Emily Brontë", "Fall, Leaves, Fall"),
        Triple("Between the dark and the daylight, / Comes a pause in the day's occupations.", "Henry Wadsworth Longfellow", "The Children's Hour"),
        Triple("Little Lamb who made thee / Dost thou know who made thee.", "William Blake", "The Lamb"),
    )

    /** 展示用引言：正文按诗句分隔折行，署名预拼为 "— 作者, 篇名"（素材原文英文，无译文）。 */
    val items: List<Quote> = RAW.map { (text, author, work) ->
        Quote(
            text = text.replace(" / ", "\n"),
            byline = "\u2014 $author, $work",
        )
    }

    val count: Int get() = items.size

    /** 冷启动推进：lastShown 为上一次展示的下标（首启 -1），+1 后对 100 取模回绕。 */
    fun nextIndex(lastShown: Int): Int = Math.floorMod(lastShown + 1, items.size)
}
