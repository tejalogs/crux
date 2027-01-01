package org.crux.rss

/** Living, making and believing: the topics furthest from the news. */
internal val curatedLifeTopics: List<CuratedRssDirectory.Category> =
    listOf(
        curatedTopic(
            name = "Health and psychology",
            description = "Mind and body, explained by people who work with the evidence",
            CuratedEntry(
                "Greater Good Magazine",
                "https://greatergood.berkeley.edu/rss",
                "Research on kindness, relationships and wellbeing, made practical",
            ),
            CuratedEntry(
                "Clearer Thinking",
                "https://www.clearerthinking.org/blog-feed.xml",
                "Practical ways to reason better and know yourself",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Psychiatry at the Margins",
                "https://www.psychiatrymargins.com/feed",
                "A psychiatrist thinks carefully about mental illness. Some posts may be paid.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Your Local Epidemiologist",
                "https://yourlocalepidemiologist.substack.com/feed",
                "Public health evidence for daily life, from the US. Some posts may be paid.",
                CuratedPace.longForm,
            ),
        ),
        curatedTopic(
            name = "Nature and environment",
            description = "Wildlife, places and the climate",
            CuratedEntry(
                "bioGraphic",
                "https://biographic.com/feed/",
                "Reported stories about wildlife and conservation",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "Yale Environment 360",
                "https://e360.yale.edu/feed.xml",
                "Reports on the global environment, from Yale. Many are short news items.",
            ),
            CuratedEntry(
                "Dialogue Earth",
                "https://dialogue.earth/en/feed/",
                "Environment news from Asia, Africa and Latin America. About one a day.",
            ),
            CuratedEntry(
                "Edge Effects",
                "https://edgeeffects.net/feed/",
                "Essays on people, places and nature, from university writers",
                CuratedPace.longForm,
            ),
        ),
        curatedTopic(
            name = "Books, art and culture",
            description = "Reading, looking and thinking for their own sake",
            CuratedEntry(
                "The Public Domain Review",
                "https://publicdomainreview.org/rss.xml",
                "Curious essays on forgotten books, images and ideas",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "The Paris Review Daily",
                "https://www.theparisreview.org/blog/feed/",
                "Literary essays, interviews and criticism",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Words Without Borders",
                "https://wordswithoutborders.org/feed/",
                "New stories and poems from around the world, translated into English",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "The Point",
                "https://thepointmag.com/feed/",
                "Essays that take philosophy into everyday life",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Crypto de' Medici",
                "https://cryptodemedici.medium.com/feed/",
                "Personal essays on spirituality and body energy, not on crypto. Posts rarely.",
                CuratedPace.unhurried,
            ),
        ),
        curatedTopic(
            name = "Craft, design and work",
            description = "How things are made, and what it takes to do it well",
            CuratedEntry(
                "The Creative Independent",
                "https://thecreativeindependent.com/feed.xml",
                "Working artists talk about how they make things",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Design Observer",
                "https://designobserver.com/feed/",
                "Essays on design and how it shapes public life",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Construction Physics",
                "https://www.construction-physics.com/feed",
                "How things get built, and why building is hard. Some posts are paid.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Commoncog",
                "https://commoncog.com/rss/",
                "How people build skill and judgement at work. Some posts may be paid.",
                CuratedPace.longForm,
            ),
        ),
        curatedTopic(
            name = "Dharma & Indian Tradition",
            description = "Vedanta, the Gita, temples, music and festivals",
            CuratedEntry(
                "Hinduism Today",
                "https://www.hinduismtoday.com/feed/",
                "Hindu festivals, home life and teaching. Four issues a year.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Indica Today",
                "https://www.indica.today/feed/",
                "Long essays on Indian philosophy, epics and temples, from a Hindu view",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Advaita Vision",
                "https://www.advaita-vision.org/feed/",
                "Essays, questions and answers on Advaita Vedanta by several writers",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "Madras Heritage and Carnatic Music",
                "https://sriramv.com/feed/",
                "Historian Sriram V on old Madras, its temples and its music",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "Gita Daily",
                "https://gitadaily.com/feed/",
                "Short reflections on the Bhagavad Gita, from the Hare Krishna tradition",
            ),
            CuratedEntry(
                "The Dharma Dispatch",
                "https://www.dharmadispatch.in/rss/",
                "Essays on Indian history and culture, from a Hindu view",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "Random Musings",
                "https://pingaligopi.in/feed/",
                "Pingali Gopi reviews books on Indian culture, from a Hindu view",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Tattvavada E-LIB",
                "https://tattvavadalibrary.wordpress.com/feed/",
                "Old journals and articles on Dvaita Vedanta, mostly as PDF links",
            ),
        ),
    )
