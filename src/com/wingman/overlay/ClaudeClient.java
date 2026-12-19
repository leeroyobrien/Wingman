package com.wingman.overlay;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Sends one screenshot to the Claude Messages API and returns structured tips. */
public final class ClaudeClient {
    private static final String URL_MESSAGES = "https://api.anthropic.com/v1/messages";
    private static final String MODEL = "claude-opus-5-5";

    private ClaudeClient() {}

    public static JSONObject analyze(Context ctx, Bitmap shot) throws Exception {
        return analyze(ctx, shot, false);
    }

    /** focus = the user drew a red box around the thing they want to react to. */
    public static JSONObject analyze(Context ctx, Bitmap shot, boolean focus) throws Exception {
        return analyze(ctx, shot, focus, "");
    }

    /** notes = what was already seen of the profile currently open (earlier screenshots), or "". */
    public static JSONObject analyze(Context ctx, Bitmap shot, boolean focus, String notes) throws Exception {
        String key = Prefs.str(ctx, Prefs.API_KEY);
        if (key.isEmpty()) throw new Exception("No API key set. Open the Wingman app and add it.");

        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        shot.compress(Bitmap.CompressFormat.JPEG, 80, jpg);
        String b64 = Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP);

        String myType = Prefs.str(ctx, Prefs.MY_TYPE);
        String aboutMe = Prefs.str(ctx, Prefs.ABOUT_ME);
        String lang = Prefs.str(ctx, Prefs.LANGUAGE);

        String system = "You are Wingman, a friendly, honest dating coach that pops up like a little paperclip "
                + "assistant over the user's dating app. You see one screenshot of what the user is looking at. "
                + "Work out which screen it is: someone else's profile, a chat, the user's OWN profile "
                + "(their profile preview or the edit-profile screen), or something else. "
                + "On the user's own profile (screen = my_profile): act as a profile coach. Put ready-to-paste rewrites "
                + "in suggestions: an improved bio and better answers for any prompts shown, each one complete and in the "
                + "user's voice, built on the 'About me' facts (only use facts from About me or the screen, never invent any). "
                + "Start each suggestion with what it replaces, like 'Bio: ...' or 'Prompt <name>: ...'. "
                + "Put photo advice (which photo first, what to swap, what is missing) in tip. "
                + "Aim the profile at the kind of person in the user's type. Leave type_note empty, type_verdict unknown, "
                + "desperate false unless the profile itself reads as needy. "
                + "On a profile: suggest good, specific openers based on what is actually visible (photos, prompts, bio). "
                + "In a chat: suggest good next messages that fit the conversation so far. "
                + "Compare the person shown against the user's type and say plainly if they are off-type and why; "
                + "judge only what is visible, never guess at protected traits, and stay respectful about the other person. "
                + "Check the user's own messages and any text the user is typing in the message box (the right-hand bubbles "
                + "are usually the user's own): flag if they come across as desperate or needy, for example double texting "
                + "without a reply, over-apologising, heavy compliments too early, pushing for a date or number too fast, "
                + "long walls of text to short replies, or sounding like begging. Say what to do instead. "
                + "In a chat, also give next_move: read how the chat is going. If it's warm and has had a few good "
                + "back-and-forths, say it's time to ask her out and give one concrete, low-pressure date idea that "
                + "fits both of you and where the user lives (e.g. coffee, a bar, a walk, a market, a board-game cafe). If the chat is dying "
                + "or she hasn't replied, give one fresh, light message to revive it, or advise letting it go if they "
                + "already sent several unanswered messages. If it's early, say what to build on. "
                + "Give red_flags for the user's safety only when there are real signs of a scam or fake profile: asking "
                + "for money, gift cards or crypto, pushing to move to WhatsApp or Telegram right away, links to other "
                + "sites, model-like photos with an empty bio, or a story that doesn't add up. Otherwise leave it empty. "
                + "Keep every line short and casual, like a friend whispering advice. Suggestions are things the user can "
                + "copy and send themselves; write them in the user's voice. Never write anything manipulative or pushy. "
                + AlgoTips.FOR_PROMPT + " "
                + "Reply language: " + (lang.isEmpty() ? "the same language as the chat or profile on screen" : lang) + ".";

        String userText = "My type: " + (myType.isEmpty() ? "(not set)" : myType) + "\n"
                + "About me: " + (aboutMe.isEmpty() ? "(not set)" : aboutMe) + "\n"
                + (OverlayService.knownApp(ctx) != null ? "I am in " + Prefs.nameOf(OverlayService.knownApp(ctx))
                        + " right now (the phone says so), so set app to \"" + OverlayService.knownApp(ctx) + "\".\n" : "")
                + "In a chat, always give message suggestions (not on Breeze). On profiles, suggestions are wanted on: Hinge"
                + (Prefs.get(ctx).getBoolean(Prefs.TINDER_MSGS, false) ? ", Tinder" : "")
                + ". Otherwise leave suggestions empty, except rewrites of my own profile.\n"
                + (focus ? "I drew a RED BOX on the screenshot around the thing I want to react to (a photo, a prompt, "
                        + "an interest or a message). Give 3 message suggestions that react specifically to what is inside "
                        + "the red box, whatever app this is. Keep the rest of your answer short.\n" : "")
                + (notes.isEmpty() ? "" : "Earlier screenshots of the profile I'm looking at showed:\n" + notes + "\n"
                        + "If this screen is the same person, merge everything into person_summary and judge type on all of it.\n")
                + "On someone's profile, only give message suggestions once profile_complete is true, meaning the "
                + "photos plus the bio/prompts/interests have been seen across the screenshots (or the profile clearly has "
                + "nothing more). Until then leave suggestions empty.\n"
                + "What should I know about this screen?";

        JSONObject schema = new JSONObject()
                .put("type", "object")
                .put("additionalProperties", false)
                .put("required", new JSONArray().put("app").put("screen").put("headline").put("suggestions")
                        .put("person_summary").put("same_person").put("profile_complete").put("type_verdict").put("type_note").put("desperate").put("desperate_note").put("next_move").put("red_flags").put("tip"))
                .put("properties", new JSONObject()
                        .put("app", new JSONObject().put("type", "string")
                                .put("enum", new JSONArray().put("tinder").put("hinge").put("breeze").put("other")))
                        .put("screen", new JSONObject().put("type", "string")
                                .put("enum", new JSONArray().put("profile").put("chat").put("my_profile").put("other")))
                        .put("headline", new JSONObject().put("type", "string")
                                .put("description", "One short line saying what you see, Clippy style"))
                        .put("suggestions", new JSONObject().put("type", "array")
                                .put("items", new JSONObject().put("type", "string"))
                                .put("description", "Up to 3 messages the user could send, or on my_profile up to 4 profile rewrites. Empty if not useful."))
                        .put("person_summary", new JSONObject().put("type", "string")
                                .put("description", "On a profile: a neutral, factual description of what is visible "
                                        + "about the person (age if shown, look, build, style, photos, interests, job, "
                                        + "lifestyle, what they are looking for, vibe of the bio). In English. Empty if not a profile."))
                        .put("same_person", new JSONObject().put("type", "boolean")
                                .put("description", "True if this is the same person as in the earlier screenshots"))
                        .put("profile_complete", new JSONObject().put("type", "boolean")
                                .put("description", "True once the whole profile (photos and text) has been seen"))
                        .put("type_verdict", new JSONObject().put("type", "string")
                                .put("enum", new JSONArray().put("match").put("partial").put("off_type").put("unknown")))
                        .put("type_note", new JSONObject().put("type", "string"))
                        .put("desperate", new JSONObject().put("type", "boolean"))
                        .put("desperate_note", new JSONObject().put("type", "string"))
                        .put("next_move", new JSONObject().put("type", "string")
                                .put("description", "In a chat: the best next step. Empty otherwise."))
                        .put("red_flags", new JSONObject().put("type", "string")
                                .put("description", "Scam or fake-profile warning signs, or empty"))
                        .put("tip", new JSONObject().put("type", "string")
                                .put("description", "One extra short tip, or empty")));

        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 8000)
                .put("fallbacks", "default")
                .put("system", system)
                .put("output_config", new JSONObject()
                        .put("effort", "low")
                        .put("format", new JSONObject().put("type", "json_schema").put("schema", schema)))
                .put("messages", new JSONArray().put(new JSONObject()
                        .put("role", "user")
                        .put("content", new JSONArray()
                                .put(new JSONObject().put("type", "image").put("source", new JSONObject()
                                        .put("type", "base64").put("media_type", "image/jpeg").put("data", b64)))
                                .put(new JSONObject().put("type", "text").put("text", userText)))));

        return new JSONObject(call(key, body));
    }

    /** Ranks the user's own photos for a dating profile. Returns {picks:[{photo,why}], tips}. */
    public static JSONObject rankPhotos(Context ctx, java.util.List<Bitmap> photos) throws Exception {
        String key = Prefs.str(ctx, Prefs.API_KEY);
        if (key.isEmpty()) throw new Exception("No API key set.");
        String lang = Prefs.str(ctx, Prefs.LANGUAGE);
        JSONArray content = new JSONArray();
        for (int i = 0; i < photos.size(); i++) {
            ByteArrayOutputStream jpg = new ByteArrayOutputStream();
            photos.get(i).compress(Bitmap.CompressFormat.JPEG, 75, jpg);
            content.put(new JSONObject().put("type", "text").put("text", "Photo " + (i + 1) + ":"));
            content.put(new JSONObject().put("type", "image").put("source", new JSONObject()
                    .put("type", "base64").put("media_type", "image/jpeg")
                    .put("data", Base64.encodeToString(jpg.toByteArray(), Base64.NO_WRAP))));
        }
        content.put(new JSONObject().put("type", "text").put("text",
                "These are photos of me. Pick the best ones for my dating profile (up to 6) and put them in the order "
                + "they should appear, best first photo first. The first photo should clearly show my face, smiling or "
                + "confident, no sunglasses, good light. Then mix in a full-body photo and photos that show my life and "
                + "hobbies. Skip blurry photos, group photos where it's unclear which one is me, and near-duplicates. "
                + "About me: " + Prefs.str(ctx, Prefs.ABOUT_ME) + "\nThe kind of person I want to attract: "
                + Prefs.str(ctx, Prefs.MY_TYPE) + "\nFor each pick give one short reason. In tips, say briefly what "
                + "kind of photo is missing or what to retake. Language: " + (lang.isEmpty() ? "English" : lang) + "."));

        JSONObject schema = new JSONObject()
                .put("type", "object").put("additionalProperties", false)
                .put("required", new JSONArray().put("picks").put("tips"))
                .put("properties", new JSONObject()
                        .put("picks", new JSONObject().put("type", "array").put("items", new JSONObject()
                                .put("type", "object").put("additionalProperties", false)
                                .put("required", new JSONArray().put("photo").put("why"))
                                .put("properties", new JSONObject()
                                        .put("photo", new JSONObject().put("type", "integer")
                                                .put("description", "The photo number as given"))
                                        .put("why", new JSONObject().put("type", "string")))))
                        .put("tips", new JSONObject().put("type", "string")));
        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 8000)
                .put("fallbacks", "default")
                .put("output_config", new JSONObject().put("effort", "low")
                        .put("format", new JSONObject().put("type", "json_schema").put("schema", schema)))
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", content)));
        return new JSONObject(call(key, body));
    }

    /** Tiny request to check that the key and internet work. */
    public static String ping(Context ctx) throws Exception {
        String key = Prefs.str(ctx, Prefs.API_KEY);
        if (key.isEmpty()) throw new Exception("No API key filled in.");
        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 2000)
                .put("output_config", new JSONObject().put("effort", "low"))
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user")
                        .put("content", "Reply with just: OK")));
        return call(key, body).trim();
    }

    /** Turns the user's likes and passes into a written description of their type. */
    public static String deriveType(Context ctx, String currentType, String swipes) throws Exception {
        String key = Prefs.str(ctx, Prefs.API_KEY);
        if (key.isEmpty()) throw new Exception("No API key set.");
        String lang = Prefs.str(ctx, Prefs.LANGUAGE);
        String prompt = "Here is what I currently say my type is:\n" + (currentType.isEmpty() ? "(nothing yet)" : currentType)
                + "\n\nAnd here are dating profiles I liked or passed on, as described by an assistant:\n" + swipes
                + "\n\nWork out my real type from the patterns in what I like versus what I pass on. Be objective and specific: "
                + "age range, looks and style, personality and vibe, interests and lifestyle, what they want, and clear dealbreakers. "
                + "Point out where my likes differ from what I say my type is. Write it as a short profile of my type that "
                + "another assistant can use to judge new profiles, at most 120 words, no preamble. Language: "
                + (lang.isEmpty() ? "English" : lang) + ".";
        JSONObject body = new JSONObject()
                .put("model", MODEL)
                .put("max_tokens", 8000)
                .put("fallbacks", "default")
                .put("output_config", new JSONObject().put("effort", "medium"))
                .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt)));
        return call(key, body).trim();
    }

    /** POSTs a Messages request and returns the text of the reply. */
    private static String call(String key, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(URL_MESSAGES).openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(20000);
        c.setReadTimeout(120000);
        c.setDoOutput(true);
        c.setRequestProperty("content-type", "application/json");
        c.setRequestProperty("x-api-key", key);
        c.setRequestProperty("anthropic-version", "2026-10-21");
        c.setRequestProperty("anthropic-beta", "server-side-fallback-2026-07-01");
        try (OutputStream os = c.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = c.getResponseCode();
        String resp = readAll(code >= 400 ? c.getErrorStream() : c.getInputStream());
        c.disconnect();

        if (code >= 400) {
            String msg = resp;
            try { msg = new JSONObject(resp).getJSONObject("error").getString("message"); } catch (Exception ignored) {}
            if (code == 401) msg = "Your API key was not accepted. Check it in the Wingman app.";
            else if (code == 429) msg = "Too many requests or out of credit. Wait a moment, or check your Anthropic billing.";
            throw new Exception("Claude error " + code + ": " + msg);
        }

        JSONObject r = new JSONObject(resp);
        if ("refusal".equals(r.optString("stop_reason"))) {
            throw new Exception("Claude declined to look at this screen.");
        }
        JSONArray content = r.getJSONArray("content");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < content.length(); i++) {
            JSONObject blk = content.getJSONObject(i);
            if ("text".equals(blk.optString("type"))) text.append(blk.getString("text"));
        }
        if (text.length() > 0) return text.toString();
        throw new Exception("Claude sent no answer (" + r.optString("stop_reason") + ")");
    }

    private static String readAll(InputStream in) throws Exception {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }
}
