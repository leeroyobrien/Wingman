package com.wingman.overlay;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Free mode: tips without an API key and without AI. Works on the text the phone can read from the
 * dating app (bio, prompts, interests), the user's own lists, what they liked before, and a bank of
 * openers. Gives back the same shape of answer as ClaudeClient, so the pop-up looks the same.
 */
public final class FreeCoach {
    private FreeCoach() {}

    private static final Random RND = new Random();

    // ---------- opener bank: topic -> keywords, English openers, Dutch openers ----------

    private static final class Topic {
        final String[] keys, en, nl;
        Topic(String[] keys, String[] en, String[] nl) { this.keys = keys; this.en = en; this.nl = nl; }
    }

    private static String[] a(String... s) { return s; }

    private static final Topic[] TOPICS = {
        new Topic(a("dog", "dogs", "puppy", "hond", "honden", "pup"),
            a("Important question first: does your dog approve of me, or do I need to bring treats?",
              "I'm mostly here for the dog, but you seem fine too.",
              "What's your dog's name, and is it a better listener than most guys on here?"),
            a("Belangrijke vraag eerst: keurt je hond mij goed, of moet ik snoepjes meebrengen?",
              "Ik kom eigenlijk voor de hond, maar jij lijkt ook wel oké.",
              "Hoe heet je hond, en luistert die beter dan de meeste gasten hier?")),
        new Topic(a("cat", "cats", "kitten", "kat", "katten", "poes"),
            a("Is your cat the boss of the house, or do you still pretend you are?",
              "Cat person? Then you already know how to deal with someone sarcastic.",
              "What's your cat's name? I need to know who I'm competing with."),
            a("Is je kat de baas in huis, of doe je nog alsof jij dat bent?",
              "Kattenmens? Dan kan je al om met iemand die sarcastisch is.",
              "Hoe heet je kat? Ik moet weten tegen wie ik het opneem.")),
        new Topic(a("travel", "travelling", "traveling", "reizen", "trip", "backpack", "wanderlust", "vakantie"),
            a("Best place you've travelled to, and the place you'd never go back to?",
              "If I booked a trip tomorrow, where should I go, and are you coming?",
              "Window seat or aisle? This decides everything."),
            a("Leukste plek waar je ooit geweest bent, en waar je nooit meer naartoe gaat?",
              "Als ik morgen een reis boek, waar moet ik heen, en ga je mee?",
              "Raamplaats of gangpad? Hier hangt alles van af.")),
        new Topic(a("goth", "gothic", "metal", "black metal", "doom", "dark", "vampire", "witch", "heks"),
            a("Your style is way too good for this app. What's the last band you saw live?",
              "Be honest: how many black outfits do you own, and is that number still going up?",
              "Goth with good taste spotted. What are you listening to right now?"),
            a("Je stijl is veel te goed voor deze app. Welke band heb je het laatst live gezien?",
              "Eerlijk zijn: hoeveel zwarte outfits heb je, en blijft dat aantal stijgen?",
              "Goth met goede smaak gespot. Waar luister je nu naar?")),
        new Topic(a("tattoo", "tattoos", "tattoo's", "inked", "tatoeage", "piercing", "piercings"),
            a("Which tattoo has the best story behind it?",
              "Tattoos and piercings? You're officially cooler than me. Which one hurt the most?",
              "What's the next tattoo on your list?"),
            a("Welke tattoo heeft het beste verhaal?",
              "Tattoos en piercings? Je bent officieel cooler dan ik. Welke deed het meeste pijn?",
              "Wat is de volgende tattoo op je lijstje?")),
        new Topic(a("music", "concert", "concerts", "festival", "festivals", "muziek", "graspop", "rock werchter", "pukkelpop", "band"),
            a("Festival or small concert in a dark bar? Wrong answer and I'm unmatching.",
              "What song do you secretly know every word of?",
              "Best concert you've ever been to?"),
            a("Festival of klein concert in een donker café? Fout antwoord en ik unmatch.",
              "Van welk nummer ken je stiekem alle woorden?",
              "Beste concert waar je ooit geweest bent?")),
        new Topic(a("gaming", "gamer", "games", "playstation", "xbox", "nintendo", "switch", "pc", "steam", "zelda", "pokemon"),
            a("A gamer! What are you playing right now, and are you any good?",
              "Important: are you a rage-quitter or a calm loser?",
              "Co-op or 1v1? I need to know if we're a team or rivals."),
            a("Een gamer! Wat speel je nu, en ben je er goed in?",
              "Belangrijk: ben jij een rage-quitter of een rustige verliezer?",
              "Co-op of 1v1? Ik moet weten of we een team zijn of rivalen.")),
        new Topic(a("book", "books", "reading", "read", "lezen", "boeken", "fantasy", "novel"),
            a("What are you reading right now, and would you recommend it to a stranger?",
              "Book you could read ten times?",
              "Bookworm spotted. Physical books or e-reader? Choose wisely."),
            a("Wat lees je nu, en zou je het aanraden aan een vreemde?",
              "Welk boek zou je tien keer kunnen lezen?",
              "Boekenwurm gespot. Echte boeken of e-reader? Kies verstandig.")),
        new Topic(a("coffee", "koffie", "latte", "cappuccino", "espresso", "tea", "thee"),
            a("Coffee date test: what's your order? I'm judging.",
              "How many coffees does it take before you're a nice person?",
              "Best coffee spot around you? I'm asking for a future date."),
            a("Koffiedate-test: wat bestel je? Ik oordeel.",
              "Hoeveel koffies heb je nodig voor je een vriendelijk mens bent?",
              "Beste koffiezaak in de buurt? Vraag ik voor een toekomstige date.")),
        new Topic(a("food", "foodie", "cooking", "koken", "eten", "pizza", "sushi", "pasta", "restaurant"),
            a("What's the one dish you make that would make me fall for you?",
              "Pineapple on pizza: yes or no? Choose carefully.",
              "Best restaurant you've been to lately?"),
            a("Welk gerecht maak jij waarvoor ik zou vallen?",
              "Ananas op pizza: ja of nee? Kies goed.",
              "Beste restaurant waar je onlangs gegeten hebt?")),
        new Topic(a("baking", "bakken", "cake", "taart", "cookies", "koekjes"),
            a("Baker? What's your best thing to bake? I'm asking for research.",
              "I bake too. Bake-off for the first date?",
              "Cake or cookies? This is a test."),
            a("Bakker? Wat bak je het best? Vraag ik voor onderzoek.",
              "Ik bak ook. Bake-off als eerste date?",
              "Taart of koekjes? Dit is een test.")),
        new Topic(a("hiking", "wandelen", "nature", "natuur", "forest", "bos", "mountains", "bergen", "camping"),
            a("Best walk or hike you've done around here?",
              "Forest or sea? There's a right answer.",
              "Camping: fun adventure or survival horror?"),
            a("Beste wandeling die je hier in de buurt gedaan hebt?",
              "Bos of zee? Er is een juist antwoord.",
              "Kamperen: leuk avontuur of overlevingshorror?")),
        new Topic(a("gym", "fitness", "sport", "sports", "running", "lopen", "workout", "yoga", "climbing", "klimmen"),
            a("How often do you skip leg day? Be honest.",
              "What sport would you destroy me at?",
              "Gym in the morning or evening? I need to know if you're a morning person."),
            a("Hoe vaak sla je leg day over? Eerlijk zijn.",
              "In welke sport zou je mij afmaken?",
              "Sporten 's ochtends of 's avonds? Ik moet weten of je een ochtendmens bent.")),
        new Topic(a("movie", "movies", "film", "films", "series", "netflix", "horror", "anime", "marvel"),
            a("What's the last thing you binged, and was it worth it?",
              "Horror movie night: brave, or hiding behind a pillow?",
              "Movie you can quote way too much of?"),
            a("Wat heb je het laatst gebinged, en was het de moeite?",
              "Horrorfilmavond: dapper, of verstoppen achter een kussen?",
              "Van welke film kan je veel te veel citeren?")),
        new Topic(a("art", "drawing", "tekenen", "painting", "schilderen", "creative", "creatief", "photography", "fotografie"),
            a("Creative person! What are you working on right now?",
              "Can you draw me like one of your... okay never mind. What do you like making most?",
              "Show me your favourite thing you've made?"),
            a("Creatief iemand! Waar ben je nu mee bezig?",
              "Wat maak je het liefst?",
              "Wat is het mooiste dat je ooit gemaakt hebt?")),
        new Topic(a("beer", "bier", "wine", "wijn", "cocktail", "cocktails", "drinks", "pintje", "cafe", "café"),
            a("Beer, wine or cocktails? Asking so I know where to take you.",
              "Favourite bar around here? I'll pretend I already know it.",
              "What's your go-to drink on a night out?"),
            a("Bier, wijn of cocktails? Vraag ik zodat ik weet waar ik je mee naartoe neem.",
              "Favoriete café in de buurt? Ik doe wel alsof ik het al ken.",
              "Wat is je vaste drankje op café?")),
        new Topic(a("funny", "sarcastic", "sarcasm", "humor", "humour", "grappig", "sarcastisch", "memes"),
            a("You say you're funny. Prove it: best joke you know, go.",
              "Sarcasm level on a scale from 1 to 10? I'm a solid 9.",
              "Send me your best meme. This is the real compatibility test."),
            a("Je zegt dat je grappig bent. Bewijs het: beste mop die je kent, go.",
              "Sarcasmeniveau op 10? Ik zit op een stevige 9.",
              "Stuur me je beste meme. Dit is de echte compatibiliteitstest.")),
        new Topic(a("beach", "strand", "sea", "zee", "kust", "swimming", "zwemmen"),
            a("Sea in summer or in winter? Winter is underrated.",
              "Favourite spot at the coast?",
              "Beach day: sunbathing or building sandcastles?"),
            a("Zee in de zomer of in de winter? Winter wordt onderschat.",
              "Favoriete plek aan de kust?",
              "Stranddag: zonnen of zandkastelen bouwen?")),
    };

    private static final Topic GENERIC = new Topic(a(),
        a("Okay, your profile made me smile. What's something that's not on here that I should know?",
          "Quick question: what's the best thing that happened to you this week?",
          "Two truths and a lie, go. I'll guess.",
          "What would your friends say is your most annoying habit?"),
        a("Oké, je profiel deed me glimlachen. Wat staat er niet op dat ik zou moeten weten?",
          "Snelle vraag: wat was het leukste dat je deze week meemaakte?",
          "Twee waarheden en een leugen, go. Ik raad.",
          "Wat zouden je vrienden zeggen dat je meest irritante gewoonte is?"));

    private static final String[] CHAT_EN = {
        "Haha okay, you're funnier than your profile let on. What are you up to this weekend?",
        "I like talking to you. Want to continue this over a drink sometime?",
        "Tell me something about you that would surprise me.",
        "Okay important question: what's your comfort food after a bad day?",
    };
    private static final String[] CHAT_NL = {
        "Haha oké, je bent grappiger dan je profiel deed vermoeden. Wat doe je dit weekend?",
        "Ik praat graag met je. Zin om dit eens verder te zetten bij een drankje?",
        "Vertel me iets over jezelf dat me zou verrassen.",
        "Oké belangrijke vraag: wat is je troosteten na een slechte dag?",
    };

    /** Phrases that often come with scams or people who only want followers. */
    private static final String[] SCAM = {
        "telegram", "whatsapp me", "add me on", "snapchat me", "snap me", "onlyfans", "only fans", "fansly",
        "crypto", "bitcoin", "invest", "trading", "forex", "cash app", "cashapp", "paypal", "venmo",
        "sugar daddy", "sugar baby", "link in bio", "not on here much", "niet vaak hier", "rarely on here",
        "promo", "verified only", "spoil me", "gift card",
    };

    private static final Set<String> STOP = new HashSet<String>(java.util.Arrays.asList(
        "the", "and", "you", "your", "for", "with", "that", "this", "have", "are", "not", "but", "just", "like",
        "love", "what", "when", "about", "from", "they", "will", "would", "can", "who", "how", "all", "more",
        "een", "het", "van", "ik", "je", "jij", "mijn", "niet", "met", "voor", "dat", "die", "zijn", "maar",
        "ook", "wat", "hoe", "als", "naar", "nog", "wel", "heb", "ben", "kan", "geen", "veel", "graag",
        "nope", "pass", "skip", "message", "km", "away", "kilometers", "miles", "lives", "woont", "send",
        "rose", "comment", "prompt", "liked", "passed", "tinder", "hinge", "breeze", "profile"));

    // ---------- main entry ----------

    /**
     * text = the words the phone could read on screen; draft = what's typed in the message box (chats);
     * focus = the user pointed at something (text is then only what's inside the box).
     */
    public static JSONObject analyze(Context c, String text, String app, boolean chat, String draft, boolean focus) {
        JSONObject r = new JSONObject();
        try {
            String low = " " + text.toLowerCase(Locale.ROOT).replace('\u00B7', ' ') + " ";
            boolean nl = dutch(c, low);
            r.put("app", app == null ? "other" : app);
            r.put("screen", chat ? "chat" : (text.trim().isEmpty() ? "other" : "profile"));
            r.put("profile_complete", true);
            r.put("same_person", true);
            r.put("person_summary", text.length() > 400 ? text.substring(0, 400) : text);
            r.put("headline", nl ? "Wingman (gratis)" : "Wingman (free)");

            // Type check against the user's own lists, age range and what they liked before.
            List<String> good = hits(low, list(c, Prefs.GOOD_SIGNS));
            List<String> bad = hits(low, list(c, Prefs.DEALBREAKERS));
            int age = age(text);
            int min = Prefs.intOf(c, Prefs.AGE_MIN), max = Prefs.intOf(c, Prefs.AGE_MAX);
            boolean ageOut = age > 0 && ((min > 0 && age < min) || (max > 0 && age > max));
            String[] learned = learned(c, low);
            String verdict, note;
            if (!bad.isEmpty() || ageOut) {
                verdict = "off_type";
                StringBuilder sb = new StringBuilder();
                if (!bad.isEmpty()) sb.append(nl ? "Dealbreaker: " : "Dealbreaker: ").append(join(bad));
                if (ageOut) sb.append(sb.length() > 0 ? ". " : "").append(nl ? "Leeftijd " : "Age ").append(age)
                        .append(nl ? " valt buiten je " : " is outside your ").append(min).append("-").append(max);
                note = sb.toString();
            } else if (good.size() >= 2 || (good.size() == 1 && !learned[0].isEmpty())) {
                verdict = "match";
                note = (nl ? "Past bij je: " : "Fits you: ") + join(good) + (learned[0].isEmpty() ? "" : ", " + learned[0]);
            } else if (good.size() == 1 || !learned[0].isEmpty()) {
                verdict = "partial";
                note = (nl ? "Iets van je type: " : "Some of your type: ") + (good.isEmpty() ? learned[0] : join(good));
            } else {
                verdict = "unknown";
                note = nl ? "Te weinig tekst om te beoordelen. Kijk naar de foto's of vraag het Claude."
                          : "Not enough text to judge. Check the photos, or ask Claude.";
            }
            if (!learned[1].isEmpty() && !"off_type".equals(verdict)) {
                note += (nl ? ". Vaak geskipt bij jou: " : ". You often pass on: ") + learned[1];
            }
            r.put("type_verdict", chat ? "unknown" : verdict);
            r.put("type_note", chat ? "" : note);

            List<String> scam = hits(low, java.util.Arrays.asList(SCAM));
            r.put("red_flags", scam.isEmpty() ? "" : (nl ? "mogelijk nep of reclame (" : "possible fake or promo account (") + join(scam) + ")");

            // How the user's own message comes across (chats).
            String desp = desperate(draft == null ? "" : draft, nl);
            r.put("desperate", !desp.isEmpty());
            r.put("desperate_note", desp);

            // Openers / replies from the bank.
            r.put("suggestions", new JSONArray(pick(c, low, chat, focus, nl)));
            r.put("next_move", chat ? (nl ? "Hou het kort en luchtig. Na een paar leuke berichten: stel een drankje voor."
                    : "Keep it short and light. After a few good messages, suggest a drink.") : "");
            r.put("tip", "");
        } catch (Exception ignored) {}
        return r;
    }

    // ---------- pieces ----------

    private static boolean dutch(Context c, String low) {
        String lang = Prefs.str(c, Prefs.LANGUAGE).toLowerCase(Locale.ROOT);
        if (lang.contains("dutch") || lang.contains("nederlands") || lang.contains("vlaams") || lang.equals("nl")) return true;
        if (!lang.isEmpty()) return false;
        int d = 0, e = 0;
        for (String w : new String[]{" de ", " het ", " een ", " ik ", " niet ", " en ", " van ", " je ", " mijn "}) if (low.contains(w)) d++;
        for (String w : new String[]{" the ", " a ", " i ", " not ", " and ", " of ", " you ", " my ", " is "}) if (low.contains(w)) e++;
        return d > e;
    }

    private static List<String> list(Context c, String key) {
        List<String> out = new ArrayList<String>();
        for (String s : Prefs.str(c, key).split("[,\n;]")) {
            s = s.trim().toLowerCase(Locale.ROOT);
            if (s.length() >= 2) out.add(s);
        }
        return out;
    }

    private static List<String> hits(String low, List<String> words) {
        List<String> out = new ArrayList<String>();
        for (String w : words) {
            if (has(low, w)) out.add(w);
        }
        return out;
    }

    /** Whole-word (or whole-phrase) match, so "art" doesn't match "party". */
    private static boolean has(String low, String w) {
        return Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(w) + "(?![\\p{L}\\p{N}])").matcher(low).find();
    }

    private static final Pattern AGE = Pattern.compile("(?:^|[\\s,\u00B7])(1[89]|[2-5][0-9])(?=$|[\\s,\u00B7])(?!\\s*(?:km|mi|kilom|mile|cm|m\\b))");

    /** The first plausible age on the screen (profiles show "Name, 24" or "Name 24"), or 0. */
    private static int age(String text) {
        Matcher m = AGE.matcher(text.length() > 200 ? text.substring(0, 200) : text);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /**
     * Words that keep showing up in profiles the user liked [0] or passed on [1], found in this
     * profile. Needs at least 10 ratings before it says anything.
     */
    private static String[] learned(Context c, String low) {
        String all = TipLog.readSwipes(c);
        String[] lines = all.split("\n");
        if (lines.length < 10) return new String[]{"", ""};
        Map<String, int[]> count = new HashMap<String, int[]>();
        for (String line : lines) {
            boolean liked = line.startsWith("LIKED");
            Set<String> seen = new HashSet<String>();
            for (String w : line.toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
                if (w.length() < 4 || STOP.contains(w) || !seen.add(w)) continue;
                int[] n = count.get(w);
                if (n == null) { n = new int[2]; count.put(w, n); }
                n[liked ? 0 : 1]++;
            }
        }
        List<String> likes = new ArrayList<String>(), passes = new ArrayList<String>();
        for (Map.Entry<String, int[]> e : count.entrySet()) {
            int l = e.getValue()[0], p = e.getValue()[1];
            if (l + p < 3 || !has(low, e.getKey())) continue;
            if (l >= 3 && l >= 3 * p) likes.add(e.getKey());
            else if (p >= 3 && p >= 3 * l) passes.add(e.getKey());
        }
        return new String[]{join(likes.subList(0, Math.min(3, likes.size()))), join(passes.subList(0, Math.min(3, passes.size())))};
    }

    /** Simple checks on a message before it's sent. Empty when it reads fine. */
    static String desperate(String draft, boolean nl) {
        String d = draft.trim();
        if (d.isEmpty()) return "";
        String low = d.toLowerCase(Locale.ROOT);
        List<String> why = new ArrayList<String>();
        if (d.length() > 350) why.add(nl ? "erg lang bericht" : "very long message");
        int q = 0; for (char ch : d.toCharArray()) if (ch == '?') q++;
        if (q >= 3 || d.contains("??")) why.add(nl ? "veel vragen achter elkaar" : "lots of questions at once");
        if (d.contains("!!!")) why.add(nl ? "veel uitroeptekens" : "a lot of exclamation marks");
        String[] needy = {"please answer", "please reply", "why don't you", "why aren't you", "are you there", "hello?",
                "you there?", "did you see my", "waarom antwoord", "antwoord alsjeblieft", "ben je er nog", "hallo?",
                "heb je mijn bericht", "i love you", "ik hou van je", "i miss you", "ik mis je", "sorry for bothering",
                "sorry dat ik stoor", "you're the one", "soulmate", "marry me"};
        for (String n : needy) if (low.contains(n)) { why.add("\"" + n + "\""); break; }
        int letters = 0, caps = 0;
        for (char ch : d.toCharArray()) if (Character.isLetter(ch)) { letters++; if (Character.isUpperCase(ch)) caps++; }
        if (letters > 12 && caps * 10 > letters * 6) why.add(nl ? "in hoofdletters" : "in capitals");
        if (why.isEmpty()) return "";
        return (nl ? "Kan wat wanhopig overkomen: " : "Might come across as desperate: ") + join(why)
                + (nl ? ". Korter en luchtiger werkt beter." : ". Shorter and lighter works better.");
    }

    /** Three lines from the bank: topics found on the profile first, then general ones. */
    private static List<String> pick(Context c, String low, boolean chat, boolean focus, boolean nl) {
        List<String> pool = new ArrayList<String>();
        List<Topic> found = new ArrayList<Topic>();
        for (Topic t : TOPICS) {
            for (String k : t.keys) if (has(low, k)) { found.add(t); break; }
        }
        java.util.Collections.shuffle(found, RND);
        // One from each matching topic first, then fill up.
        for (Topic t : found) pool.add(fresh(c, nl ? t.nl : t.en));
        for (Topic t : found) for (String s : nl ? t.nl : t.en) if (!pool.contains(s)) pool.add(s);
        String[] extra = chat ? (nl ? CHAT_NL : CHAT_EN) : (nl ? GENERIC.nl : GENERIC.en);
        List<String> rest = new ArrayList<String>(java.util.Arrays.asList(extra));
        java.util.Collections.shuffle(rest, RND);
        if (chat && !focus) pool.addAll(0, rest.subList(0, 2)); // chats: replies first, a topic idea last
        pool.addAll(rest);
        List<String> out = new ArrayList<String>();
        for (String s : pool) { if (!out.contains(s)) out.add(s); if (out.size() == 3) break; }
        remember(c, out);
        return out;
    }

    /** Picks a line from this topic that wasn't shown recently, so it doesn't repeat itself. */
    private static String fresh(Context c, String[] lines) {
        String used = Prefs.get(c).getString("free_used", "");
        List<String> options = new ArrayList<String>();
        for (String s : lines) if (!used.contains(s)) options.add(s);
        if (options.isEmpty()) options = java.util.Arrays.asList(lines);
        return options.get(RND.nextInt(options.size()));
    }

    private static void remember(Context c, List<String> shown) {
        String used = Prefs.get(c).getString("free_used", "");
        StringBuilder sb = new StringBuilder();
        for (String s : shown) sb.append(s).append('\n');
        String all = sb + used;
        if (all.length() > 3000) all = all.substring(0, 3000);
        Prefs.get(c).edit().putString("free_used", all).apply();
    }

    private static String join(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) { if (sb.length() > 0) sb.append(", "); sb.append(s); }
        return sb.toString();
    }

    // ---------- "Ask Claude": a ready-made question for the free Claude app ----------

    public static String question(Context c, String app, boolean chat, boolean focus) {
        boolean nl = dutch(c, " ");
        String type = Prefs.str(c, Prefs.MY_TYPE);
        String about = Prefs.str(c, Prefs.ABOUT_ME);
        String where = app == null ? "a dating app" : Prefs.nameOf(app);
        StringBuilder q = new StringBuilder();
        if (chat) {
            q.append("This is a screenshot of my chat on ").append(where).append(". ")
             .append("Give me 3 short replies I could send next, funny and a bit sarcastic, not desperate. ")
             .append("Also tell me in one line if my last message comes across as desperate, and what my next move should be.");
        } else {
            q.append("This is a screenshot of a profile on ").append(where).append(". ")
             .append("Tell me in two lines if she fits my type, then give me 3 short openers that react to something specific on her profile, funny and a bit sarcastic.");
        }
        if (focus) q.append(" I drew a red box around the part I want to react to; make the messages about that.");
        if (!type.isEmpty()) q.append("\n\nMy type: ").append(type);
        if (!about.isEmpty()) q.append("\nAbout me: ").append(about);
        q.append(nl ? "\n\nAnswer in Dutch (Flemish)." : "");
        q.append("\nI'll send everything myself.");
        return q.toString();
    }
}
