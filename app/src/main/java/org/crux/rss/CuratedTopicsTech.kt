package org.crux.rss

/** Computers and the people who write about them. Feeds that post a lot or are partly paid say so. */
internal val curatedTechTopics: List<CuratedRssDirectory.Category> =
    listOf(
        curatedTopic(
            name = "AI & Frontier Research",
            description = "How AI is made, what it can do and what it changes",
            CuratedEntry(
                "OpenAI Research & News",
                "https://openai.com/news/rss.xml",
                "OpenAI's own announcements and product news, in brief. Posts often.",
            ),
            CuratedEntry(
                "Google DeepMind",
                "https://deepmind.google/blog/rss.xml",
                "Google DeepMind's own news about its AI models and science",
            ),
            CuratedEntry(
                "Simon Willison's Weblog",
                "https://simonwillison.net/atom/entries/",
                "A developer tries out AI tools and writes down what he learns",
            ),
            CuratedEntry(
                "MIT Technology Review - AI",
                "https://www.technologyreview.com/topic/artificial-intelligence/feed",
                "Reporting on AI and new technology. Some articles are paid.",
            ),
            CuratedEntry(
                "Import AI",
                "https://importai.substack.com/feed",
                "A newsletter on AI research and policy",
            ),
            CuratedEntry(
                "Latent Space",
                "https://www.latent.space/feed",
                "Podcast episodes and very long AI news digests. Posts often.",
            ),
            CuratedEntry(
                "AI Weirdness",
                "https://www.aiweirdness.com/rss/",
                "A laser scientist on odd AI, and lately on lasers. Some posts are paid.",
                CuratedPace.unhurried,
            ),
        ),
        curatedTopic(
            name = "Tech & Engineering",
            description = "Technology news and the stories behind it",
            CuratedEntry(
                "Hacker News",
                "https://news.ycombinator.com/rss",
                "Links that programmers are discussing, without article text. Posts often.",
            ),
            CuratedEntry(
                "Ars Technica",
                "https://feeds.arstechnica.com/arstechnica/index",
                "Technology, science and policy news. Posts often.",
            ),
            CuratedEntry(
                "The Verge",
                "https://www.theverge.com/rss/index.xml",
                "Technology and culture news. Posts often.",
            ),
            CuratedEntry(
                "404 Media",
                "https://www.404media.co/rss/",
                "Investigative reporting on technology. Some articles are paid.",
            ),
            CuratedEntry(
                "Stratechery",
                "https://stratechery.com/feed/",
                "Analysis of technology companies. Some posts are paid.",
            ),
            CuratedEntry(
                "LWN.net",
                "https://lwn.net/headlines/rss",
                "News about Linux and free software, routine updates too. Posts often.",
            ),
            CuratedEntry(
                "The Register",
                "https://www.theregister.com/feed/",
                "News on business technology, told with dry humor. Posts often.",
            ),
            CuratedEntry(
                "Inside Orchard",
                "https://insideorchard.com/essays?format=rss",
                "Short essays on Apple, AI and the technology industry",
                CuratedPace.unhurried,
            ),
            CuratedEntry(
                "This Week in Tech",
                "https://feeds.twit.tv/twit.xml",
                "Episode pages of a weekly podcast on technology news",
            ),
        ),
        curatedTopic(
            name = "Phones and computers",
            description = "News and how-to guides for the devices you use",
            CuratedEntry(
                "It's FOSS",
                "https://itsfoss.com/rss/",
                "Linux and free software for everyday users. Posts often.",
            ),
            CuratedEntry(
                "gHacks",
                "https://www.ghacks.net/feed/",
                "Windows, browser, app and security news. Posts often.",
            ),
            CuratedEntry(
                "Guiding Tech",
                "https://www.guidingtech.com/feed/",
                "How-to guides for phones and computers, and buying guides",
            ),
            CuratedEntry(
                "MacRumors",
                "https://feeds.macrumors.com/MacRumors-All",
                "Apple news, rumors and shopping deals. Posts often.",
            ),
            CuratedEntry(
                "iMore",
                "https://www.imore.com/feeds.xml",
                "Apple news, opinion and shopping deals",
            ),
        ),
        curatedTopic(
            name = "Privacy & Security",
            description = "Your rights online, and how systems are attacked and defended",
            CuratedEntry(
                "Electronic Frontier Foundation",
                "https://www.eff.org/rss/updates.xml",
                "News from a group that campaigns for privacy and rights online",
            ),
            CuratedEntry(
                "Krebs on Security",
                "https://krebsonsecurity.com/feed/",
                "Investigative reporting on online crime",
            ),
            CuratedEntry(
                "Schneier on Security",
                "https://www.schneier.com/feed/atom/",
                "A security expert on privacy, codes and public policy",
            ),
        ),
        curatedTopic(
            name = "Creative & Strategy",
            description = "Independent writers on work, decisions and business",
            CuratedEntry(
                "Farnam Street",
                "https://fs.blog/feed/",
                "Mostly podcast episode pages, on decisions and clear thinking",
            ),
            CuratedEntry(
                "Benedict Evans",
                "https://www.ben-evans.com/benedictevans?format=rss",
                "Essays on the technology industry, lately on AI. Posts rarely.",
                CuratedPace.longForm,
            ),
            CuratedEntry(
                "Seth Godin's Blog",
                "https://seths.blog/feed/",
                "A short note each day on work and ideas",
            ),
            CuratedEntry(
                "Marketing Dive",
                "https://www.marketingdive.com/feeds/news/",
                "News on brands and advertising, in summaries. Posts often.",
            ),
            CuratedEntry(
                "Life Math Money",
                "https://lifemathmoney.com/feed/",
                "Blunt advice for men on money, fitness and dating, with its own promotions",
                CuratedPace.longForm,
            ),
        ),
    )
