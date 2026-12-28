package org.crux.rss

/**
 * History, money and society, near and far. Where a source writes from a clear point of view, its
 * description says which, so nobody finds out only after following it.
 */
internal val curatedWorldTopics: List<CuratedRssDirectory.Category> =
    listOf(
        curatedTopic(
            name = "History",
            description = "The past, told by people who study it",
            CuratedEntry(
                "A Collection of Unmitigated Pedantry",
                "https://acoup.blog/feed/",
                "A historian on ancient war, states and everyday life, at great length",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "JSTOR Daily",
                "https://daily.jstor.org/feed/",
                "Short, sourced stories that link to free scholarship",
            ),
            CuratedEntry(
                "Engelsberg Ideas",
                "https://engelsbergideas.com/feed/",
                "Essays on history, statecraft and culture. Posts often.",
                CuratedPace.longForm,
            ),
        ),
        curatedTopic(
            name = "Economics and money",
            description = "How economies work, from world problems to your own savings",
            CuratedEntry(
                "Our World in Data",
                "https://ourworldindata.org/atom.xml",
                "Research and charts on the world's largest problems",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Conversable Economist",
                "https://conversableeconomist.com/feed/",
                "An economist reads the research and explains it plainly",
            ),
            CuratedEntry(
                "VoxDev",
                "https://voxdev.org/rss.xml",
                "Economists explain what works in developing countries",
            ),
            CuratedEntry(
                "Of Dollars And Data",
                "https://ofdollarsanddata.com/feed/",
                "Personal finance and investing explained with data, from the US",
                CuratedPace.longForm,
            ),
        ),
        curatedTopic(
            name = "World and society",
            description = "Reporting and argument from different sides",
            CuratedEntry(
                "New Lines Magazine",
                "https://newlinesmag.com/feed/",
                "Reported essays from the Middle East and far beyond. Posts often.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "The Dial",
                "https://www.thedial.world/articles?format=rss",
                "Long reporting and essays from around the world",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Law & Liberty",
                "https://lawliberty.org/feed/",
                "Conservative and classical-liberal essays on law and culture. Posts often.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Dissent",
                "https://dissentmagazine.org/feed/",
                "Essays on politics and culture from the democratic left",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Pew Research Center",
                "https://www.pewresearch.org/feed/",
                "Surveys on what people think, mostly in the US. Posts often.",
            ),
            CuratedEntry(
                "DataReportal",
                "https://datareportal.com/reports?format=rss",
                "Long reports on internet use, country by country, many at once",
            ),
        ),
        curatedTopic(
            name = "India and South Asia",
            description = "Society, policy and culture in the region",
            CuratedEntry(
                "BehanBox",
                "https://behanbox.com/feed/",
                "In-depth reporting on women, work and rights across India",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Anticipating the Unintended",
                "https://publicpolicy.substack.com/feed",
                "Weekly essays on Indian public policy, from a pro-market view",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "India Development Review",
                "https://idronline.org/feed/",
                "Ideas and lessons from people working on social change. About one a day.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Dawn Prism",
                "https://www.dawn.com/feeds/prism",
                "Essays on history, culture and society from Pakistan",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "Haritha's Musings",
                "https://harithateegela.blogspot.com/feeds/posts/default",
                "Essays on India's foreign policy and history, from an Indian view",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Edukemy",
                "https://edukemy.com/blog/feed/",
                "Study notes for India's civil service exam, on geography and politics",
            ),
            CuratedEntry(
                "Venkrek in Thought",
                "https://venkrek.blogspot.com/feeds/posts/default",
                "Personal essays on life, work and cricket. Posts rarely.",
                CuratedPace.unhurried,
            ),
        ),
        curatedTopic(
            name = "Africa, Latin America and Asia",
            description = "Society, science and culture, written from close by",
            CuratedEntry(
                "Africa Is a Country",
                "https://africasacountry.com/feed",
                "Essays on African politics, culture and ideas, from the left",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "New Mandala",
                "https://www.newmandala.org/feed/",
                "Scholars explain politics and society in South-East Asia",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Pesquisa FAPESP",
                "https://revistapesquisa.fapesp.br/en/feed/",
                "Science, history and culture from Brazil, in English",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "Rest of World",
                "https://restofworld.org/feed/latest/",
                "How technology changes life outside the West",
                CuratedPace.unhurried,
            ),
        ),
    )
