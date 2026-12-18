package com.wingman.overlay;

/** What is publicly known about how Tinder, Hinge and Breeze decide who sees you (researched Dec 2026). */
public final class AlgoTips {
    private AlgoTips() {}

    public static final String TEXT =
            "TINDER\n"
            + "What Tinder itself says counts: being active (the biggest factor, and being active at the same time as others), "
            + "distance, your interests and lifestyle info, photos similar to ones someone liked before, and how often people like or nope you. "
            + "It says the old hidden 'Elo' score is gone.\n"
            + "\u2022 Open it a little every day (10-15 min) instead of one long session a week. Evenings are when most people are on.\n"
            + "\u2022 Fill in all interests and lifestyle fields; they are used for matching.\n"
            + "\u2022 Your photos get shown to people who liked similar photos, so pick photos that fit the people you want (your style, your hobbies).\n"
            + "\u2022 Be picky: swiping right on everyone is widely believed to hurt you (not confirmed by Tinder).\n"
            + "\u2022 Reply to your matches; Tinder says it looks at message behaviour.\n"
            + "\u2022 Turn on Smart Photos so it learns which photo works best first.\n"
            + "\u2022 Don't delete and remake your account for a 'new user boost'. It's a common way to get banned.\n\n"
            + "HINGE\n"
            + "Hinge says it's based on a 'stable matching' method plus machine learning, using your preferences, who you liked or skipped, and how recently you were active. "
            + "'Most Compatible' refreshes every 24 hours.\n"
            + "\u2022 Check Most Compatible and Standouts every day.\n"
            + "\u2022 Like with a comment on a photo or prompt instead of a plain like; it starts the chat for you.\n"
            + "\u2022 Save roses for Standouts you really like; Hinge claims a rose is twice as likely to lead to a date.\n"
            + "\u2022 Write prompts that are easy to reply to (an unusual hobby or project is perfect for this).\n"
            + "\u2022 Only set hard dealbreakers you really mean; too many filters shrink who you're shown.\n"
            + "\u2022 Use 'We met' after a date; it's feedback for the matching.\n\n"
            + "BREEZE\n"
            + "No chat: a match goes straight to a planned date at a partner bar, and you only pay when you go. "
            + "A new selection of people arrives every day at 19:00; Breeze doesn't publish how it picks them.\n"
            + "\u2022 Open it every day around 19:00 and decide quickly.\n"
            + "\u2022 Give lots of availability so dates actually get planned.\n"
            + "\u2022 Photos and bio do all the work because there's no chat, so put your best photos and your most interesting hook there.\n"
            + "\u2022 Don't cancel: you lose what you paid, and reviewers say your account can be frozen for a couple of days.\n\n"
            + "ALL APPS\n"
            + "No bots, auto-swipers or second accounts: they break the rules and get you banned. "
            + "Activity, a complete profile and real conversations are what the algorithms reward.\n\n"
            + "Sources: Tinder help centre 'Powering Tinder', Hinge via Bustle, Breeze App Store listing, SwipeStats.";

    /** Short version for the bubble's instructions. */
    public static final String FOR_PROMPT =
            "If you can tell which dating app is on screen, make the tip specific to that app's algorithm when useful. "
            + "Tinder: activity (daily, same time as others) matters most; interests/lifestyle fields are used; photos are "
            + "shown to people who liked similar photos; replying to matches counts; don't swipe right on everyone. "
            + "Hinge: preferences, likes/skips and recent activity drive Most Compatible (daily) and Standouts; comment on a "
            + "photo or prompt instead of a plain like; roses for Standouts. Breeze: no chat, matches become planned bar "
            + "dates, a new selection arrives daily at 19:00, give lots of availability, never cancel.";
}
