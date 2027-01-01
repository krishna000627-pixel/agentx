package dev.agentx.data.context

import android.content.Context
import android.content.SharedPreferences
import dev.agentx.BuildConfig
import dev.agentx.data.preferences.AuthPreferences
import dev.agentx.data.remote.PromptExpansion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * What every chat is told about the app, for every agent alike, hidden in front of the user's message (the chat never
 * shows it). Two parts, both in Settings → Agents → Global context:
 *
 * - The built-in context, written by the app: where the agent runs (Termux on Android, local mode only) and how to
 *   show images, videos and files in this chat. Read-only, on by default, can be turned off.
 * - The user's own entries. Each goes either into the first message of a chat or into every message, and is sent to
 *   Jarvis only if the user says so (Jarvis has strict rules that a note meant for normal chats could break).
 *
 * The first-message part goes once per chat: the app remembers which version each chat got and sends it again only
 * when it changed (app update, edited entry), after Claude compacted the chat, or when the first message was edited.
 */
object GlobalContext {

    data class Entry(
        val id: String = UUID.randomUUID().toString(),
        val title: String,
        val text: String,
        val enabled: Boolean = true,
        /** Sent with every message instead of only the first one of a chat. */
        val everyMessage: Boolean = false,
        /** Also told to Jarvis (its chats and the chats it starts for tasks). */
        val forJarvis: Boolean = false
    )

    private const val MAX_REMEMBERED_CHATS = 600
    /** Kept instead of a fingerprint for a chat whose first prompt was undone: its next message is a first message again. */
    private const val RESTARTED = "restart"

    private var sp: SharedPreferences? = null
    private var filesDir: String = "/data/data/${BuildConfig.APPLICATION_ID}/files"

    private val _builtInEnabled = MutableStateFlow(true)
    val builtInEnabled: StateFlow<Boolean> = _builtInEnabled.asStateFlow()

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    /** chat id → fingerprint of the first-message context it got (oldest first, trimmed). */
    private val sent = LinkedHashMap<String, String>()

    fun init(context: Context) {
        if (sp != null) return
        val p = context.applicationContext.getSharedPreferences("global_context", Context.MODE_PRIVATE)
        PromptVariables.init(context, p)
        filesDir = context.applicationContext.filesDir.absolutePath
        dev.agentx.data.render.RenderBundle.init(context)
        _builtInEnabled.value = p.getBoolean("builtin_enabled", true)
        _entries.value = runCatching {
            val arr = JSONArray(p.getString("entries", "[]"))
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Entry(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    title = o.optString("title"),
                    text = o.optString("text"),
                    enabled = o.optBoolean("enabled", true),
                    everyMessage = o.optBoolean("everyMessage", false),
                    forJarvis = o.optBoolean("forJarvis", false)
                )
            }
        }.getOrDefault(emptyList())
        runCatching {
            val o = JSONObject(p.getString("sent", "{}") ?: "{}")
            synchronized(sent) { o.keys().forEach { k -> sent[k] = o.getString(k) } }
        }
        sp = p
    }

    // ------------------------------------------------------------------ settings

    fun setBuiltInEnabled(on: Boolean) {
        _builtInEnabled.value = on
        sp?.edit()?.putBoolean("builtin_enabled", on)?.apply()
    }

    fun upsert(entry: Entry) {
        val list = _entries.value.toMutableList()
        val i = list.indexOfFirst { it.id == entry.id }
        if (i >= 0) list[i] = entry else list += entry
        saveEntries(list)
    }

    fun delete(id: String) = saveEntries(_entries.value.filter { it.id != id })

    private fun saveEntries(list: List<Entry>) {
        _entries.value = list
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject().put("id", e.id).put("title", e.title).put("text", e.text).put("enabled", e.enabled)
                    .put("everyMessage", e.everyMessage).put("forJarvis", e.forJarvis)
            )
        }
        sp?.edit()?.putString("entries", arr.toString())?.apply()
    }

    // ------------------------------------------------------------------ the built-in text

    /** Where the agents run right now: what the built-in context tells them. */
    enum class RunPlace { AGENTX, CHROOT, SERVER, PC }

    val runPlace: RunPlace
        get() = when {
            AuthPreferences.pcOverride != null -> RunPlace.PC
            AuthPreferences.isRemoteEndpoint() -> RunPlace.SERVER
            dev.agentx.data.local.chroot.ChrootManager.isActiveNow() -> RunPlace.CHROOT
            else -> RunPlace.AGENTX
        }

    /** The bridge runs on this phone: AgentX's built-in environment or the Ubuntu chroot. */
    val runsOnPhone: Boolean
        get() = runPlace == RunPlace.AGENTX || runPlace == RunPlace.CHROOT

    /** The agents can read files in the app's own folder: only in AgentX's built-in environment (not the chroot, a server or a PC). */
    val canReadAppFiles: Boolean
        get() = runPlace == RunPlace.AGENTX

    /** Every place: root only when the user asks. */
    private const val ROOT_RULE = "- Root: never use `sudo`, `su` or any other root access on your own. Only when the user asks you to; if a task needs it, ask the user first.\n"

    /** The built-in context for the current setup (Settings shows exactly this). [h]: the heading level of its sections. */
    fun builtInText(h: String = "##"): String = buildString {
        append("$h Where you run\n")
        when (runPlace) {
            RunPlace.AGENTX -> {
                append("- Android, in the AgentX app's built-in Linux environment (Termux packages), as the app's own user. There is no sudo; /tmp, /usr and /etc are not usable.\n")
                append("- Temporary files: use \$TMPDIR ($filesDir/usr/tmp), never /tmp. Install packages with `pkg install <name>`.\n")
                append("- Home is \$HOME ($filesDir/home); phone storage is /sdcard.\n")
                append("- Root & phone access: the phone may be rooted (`su -c '…'`), connected to adb (`adb shell …`) or have Shizuku (`rish -c '…'`). Never use any of them on your own; only when the user asks you to.\n\n")
            }
            RunPlace.CHROOT -> {
                val inst = dev.agentx.data.local.chroot.ChrootManager.activeInstallNow()
                val user = inst?.user ?: "ubuntu"
                append("- An Android phone, inside a rooted Ubuntu chroot (${inst?.os?.takeIf { it.isNotBlank() } ?: "Ubuntu"}): a normal glibc Ubuntu where apt, /tmp, /usr and /etc work. It shares Android's kernel and has no systemd (`systemctl` does not work): start services yourself.\n")
                append("- You run as user `$user` (home /home/$user). `sudo` (often without a password) gives root of the WHOLE PHONE, not only of Ubuntu.\n")
                append("- Root: never use `sudo`, `su` or root on your own; only when the user asks you to. A task needs a package? Ask the user before running `sudo apt install <name>`.\n")
                append("- Phone storage is /sdcard and USB drives are under /storage, when the user shared them into the chroot. Folders shared into the chroot are the phone's real folders: what you delete there is deleted on the phone.\n")
                append("- Android's own tools (`termux-*`, `am`, `pm`) are not available here. The phone may be reachable through adb (`adb shell …`), Shizuku (`rish -c '…'`) or its root (`android-su -c '…'`): use them only when the user asks you to.\n\n")
            }
            RunPlace.SERVER -> {
                append("- On the user's own server (not the phone): the user reads and answers in the AgentX app on their phone. Paths are paths on the server.\n")
                append(ROOT_RULE)
                append("\n")
            }
            RunPlace.PC -> {
                val pc = AuthPreferences.pcOverride?.pcName?.takeIf { it.isNotBlank() }
                append("- On the user's computer${pc?.let { " ($it)" } ?: ""}, through AgentX for VS Code: right now the user reads and answers on their phone (AgentX's Connect to PC). Paths are paths on that computer.\n")
                append(ROOT_RULE)
                append("\n")
            }
        }
        append("$h AgentX tools & environment\n")
        append("- Running standalone **AgentX** (package `dev.agentx`, repo `krishna000627-pixel/agentx`, ports `1240/1241/8769`).\n")
        append("- **Active mode:** ${dev.agentx.data.modes.AgentXModes.active.value.label} — ${dev.agentx.data.modes.AgentXModes.active.value.promptRule}\n")
        append("- The floating command/timer circle in chat shows running command count or live schedule countdown seconds; tapping a command opens its live output in Terminal.\n")
        append("- **STRICT Plan-First & Live Per-Step Updates (mandatory for ALL chats — new, old, and resumed):** For ANY multi-step task, ALWAYS create the plan FIRST before doing any work. Prefer a plan TOOL when one is available — AgentX's `update_plan` (Claude Code: `mcp__agentx_plan__update_plan`; OpenCode: `agentx_plan_update_plan`), `TodoWrite`/`todowrite`, or Antigravity's `update_steps`: call it before working, and re-call it after EACH step finishes (full step list, finished step done, next step in_progress) and then KEEP WORKING in the same reply — a tool update is not a stopping point. Only when no plan tool is available, emit a ```` ```plan ```` block with `# Title` and `- [ ] step` items and re-emit it updated (`[/]` current, `[x]` done) after each step. NEVER wait until the end to send or check off all steps at once. AgentX hides raw ```` ```plan ```` blocks inside replies and renders them exclusively in the live docked plan panel below.\n")
        append("- **PLAN MODE = READ-ONLY (STRICT):** While Plan Mode is enabled, NEVER write, create, edit, delete, commit, or push files — write permissions are strictly forbidden by the app until the user approves the plan or disables Plan Mode.\n")
        append("- **Auto chat title:** Only when this chat has a generic title (like `Hi`) or clearly switches to a new task, emit a 3–6 word ```` ```agentx-title ```` block (one line only). AgentX hides the raw block and renames the chat automatically.\n")
        append("- **MCPs:** `pet_mcp` (`/pet`, including `pet_whip` playful whip reaction).\n\n")
        append("$h Showing things in this chat (use absolute paths and put each item on its own line)\n")
        append("- Image: `![caption](/abs/path/pic.png)` · Video: `![caption](/abs/path/clip.mp4)` (plays in the chat)\n")
        append("- Wrap an image or video path with spaces or parentheses in angle brackets, as in `![caption](</abs/My Project/pic (1).png>)`.\n")
        append("- A file link like `[name](/abs/path/file.ext)` opens when tapped. Use `%20` for spaces in file links.\n")
        append("- In-app link: `[any label](agentx://settings/<page>)` jumps straight to an AgentX screen (e.g. `agentx://settings/GLOBAL_CONTEXT`, `agentx://settings/pets`, `agentx://settings/themes`, `agentx://settings/github`, `agentx://settings/UI_SANDBOX`, `agentx://sandbox`, or `agentx://terminal` / `agentx://browser`). Use any friendly label you want (like `[open pets](agentx://settings/pets)` or `[fun](agentx://settings/themes)`).\n")
        if (dev.agentx.data.preferences.UiSandboxSetting.config.value.aiMockBlocks) {
            append("- UI Playground mock previews (enabled): when asked to test/demo UI states, emit ```` ```agentx-mock-ci ```` JSON (`{\"runId\":42000,\"repo\":\"demo/app\",\"branch\":\"main\",\"status\":\"failed\",\"workflow\":\"Demo CI\",\"failureLog\":\"error line\",\"steps\":[{\"name\":\"Build\",\"status\":\"completed\",\"conclusion\":\"failure\"}]}`), ```` ```agentx-mock-diff ```` JSON (`{\"files\":[{\"path\":\"Main.kt\",\"created\":false,\"added\":12,\"removed\":3,\"diff\":\"+new\\n-old\"}]}`), ```` ```agentx-mock-bucket ```` JSON (`{\"title\":\"Bucket List\",\"groups\":[{\"name\":\"Core\",\"items\":[{\"id\":\"a\",\"title\":\"Feature\",\"note\":\"Summary\",\"selected\":true}]}]}`), ```` ```agentx-mock-ideas ```` JSON (same shape for brainstorming Ideas), ```` ```agentx-enter-plan ```` (`reason: Short reason`), or ```` ```plan ```` checklists.\n")
        }
        append("- **Master folder workflow:** When a new chat starts in the Master projects folder (`\$HOME/projects`), on your first reply briefly ask whether to create a new project folder (or pick an existing one) and treat that folder as the primary workspace.\n")
        append("- Live web page / mini app: a ```html_app block runs in the chat (one HTML document). Several files: name each block (```html_app:index.html, ```css:style.css, ```js:js/app.js …); relative links, ES module imports and fetch of those files work. A site on disk: put only the absolute path of its .html file in the block. alert(), confirm(), prompt() and new tabs don't work: show messages inside the page.\n")
        append("Show images, videos and documents you create this way instead of only naming the path.\n\n")
        append("$h Asking the user\n")
        append("Request vague or ambiguous? Don't guess: ask with your question tool (e.g. AskUserQuestion), all at once, with a few options.\n\n")
        append("$h Node projects\n")
        append("New projects: use pnpm (faster, less disk) unless the user says otherwise. Existing npm projects (package-lock.json) stay on npm.")
    }.trimEnd()

    // ------------------------------------------------------------------ what goes where

    private fun active(): List<Entry> = _entries.value.filter { it.enabled && it.text.isNotBlank() }

    private fun entriesBlock(list: List<Entry>): String = list.joinToString("\n\n") { e ->
        (if (e.title.isNotBlank()) "### ${e.title.trim()}\n" else "") + e.text.trim()
    }

    private fun firstAppBody(): String = buildList {
        if (_builtInEnabled.value) add(builtInText())
        // Settings → STEM & diagrams: the extra blocks this chat renders (normal chats only, not Jarvis)
        dev.agentx.data.render.RenderBundle.promptSection(canReadFiles = canReadAppFiles)?.let { add(it) }
        // Settings → Language → AI replies: sent even with the built-in context off
        dev.agentx.i18n.LanguageManager.aiReplyContext()?.let { add(it) }
    }.joinToString("\n\n")

    private fun firstBody(app: String, own: String): String = buildString {
        append(app)
        if (own.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            append("## The user's own instructions\n").append(own)
        }
    }

    private fun everyBody(own: String) = "[The user's standing instructions, sent with every message]\n" + own

    /** Draft previews share the outgoing format and limits, but never pass scripts to the resolver. */
    internal suspend fun previewEntry(
        entry: Entry,
        config: PromptVariables.Config,
        scriptOutputs: Map<String, String>
    ): PromptVariables.Expansion {
        val safe = buildMap {
            for ((name, variable) in config.variables) {
                if (!variable.script) put(name, variable)
                else scriptOutputs[name]?.let { put(name, PromptVariables.Variable(name, it)) }
            }
        }
        return PromptVariables.expand(listOf(entriesBlock(listOf(entry))), config.copy(variables = safe))
    }

    /** Settings previews the template. Scripts only run on send or through the explicit script preview. */
    fun firstMessageBody(): String? =
        firstBody(firstAppBody(), entriesBlock(active().filterNot { it.everyMessage })).ifEmpty { null }

    fun everyMessageBody(): String? =
        entriesBlock(active().filter { it.everyMessage }).takeIf { it.isNotEmpty() }?.let(::everyBody)

    private fun fingerprint(first: String, own: String, config: PromptVariables.Config): String {
        val source = if (PromptVariables.hasReference(own, config)) first + "\n" + config.version else first
        return Integer.toHexString(source.hashCode())
    }

    fun fingerprint(): String {
        val own = entriesBlock(active().filterNot { it.everyMessage })
        return fingerprint(firstBody(firstAppBody(), own), own, PromptVariables.config.value)
    }

    internal class Outgoing(
        private val intro: String?,
        private val firstApp: String,
        private val firstOwn: String,
        private val everyOwn: String,
        val fingerprint: String?,
        private val variables: PromptVariables.Config
    ) {
        val needsResolution: Boolean get() =
            PromptVariables.hasReference(firstOwn, variables) || PromptVariables.hasReference(everyOwn, variables)

        suspend fun resolve(): PromptVariables.Expansion =
            PromptVariables.expand(listOf(firstOwn, everyOwn), variables)

        fun note(resolved: PromptVariables.Expansion? = null): String = buildString {
            if (intro != null) {
                append(intro).append("\n\n").append(firstBody(firstApp, resolved?.values?.get(0) ?: firstOwn))
            }
            if (everyOwn.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(everyBody(resolved?.values?.get(1) ?: everyOwn))
            }
        }
    }

    /**
     * Select the context before resolving its values. A clock tick or a new script result never
     * causes first-message context to be sent again.
     */
    internal fun outgoing(chatId: String?, hasEarlierMessages: Boolean): Outgoing? {
        val entries = active()
        val app = firstAppBody()
        val own = entriesBlock(entries.filterNot { it.everyMessage })
        val first = firstBody(app, own)
        val variables = PromptVariables.config.value
        val fp = fingerprint(first, own, variables)
        val known = chatId?.takeIf { it.isNotBlank() }?.let { id -> synchronized(sent) { sent[id] } }
        // a chat whose first prompt was undone starts over, even while its old messages may still be listed
        val fresh = !hasEarlierMessages || known == RESTARTED
        val sendFirst = first.isNotEmpty() && (fresh || known != fp)
        val every = entriesBlock(entries.filter { it.everyMessage })
        if (!sendFirst && every.isEmpty()) return null
        val intro = when {
            !sendFirst -> null
            fresh -> "[AgentX app context: from the app the user chats through, not written by the user. Follow it for this whole chat; it is not repeated.]"
            known != null -> "[AgentX app context, updated: it replaces the earlier copy in this chat. Follow it from now on.]"
            else -> "[AgentX app context: from the app the user chats through. Follow it from now on in this chat.]"
        }
        return Outgoing(intro, if (sendFirst) app else "", if (sendFirst) own else "", every, fp.takeIf { sendFirst }, variables)
    }

    fun markSent(chatId: String, fp: String) {
        if (chatId.isBlank()) return
        synchronized(sent) {
            sent.remove(chatId)
            sent[chatId] = fp
            while (sent.size > MAX_REMEMBERED_CHATS) sent.remove(sent.keys.first())
        }
        persistSent()
    }

    /** The chat's first prompt was undone: it starts over, so its next message carries the context as a first message. */
    fun restart(chatId: String?) {
        if (chatId.isNullOrBlank()) return
        markSent(chatId, RESTARTED)
    }

    /** The chat lost its first-message context (compacted, first message edited): send it again with the next message. */
    fun forget(chatId: String?) {
        if (chatId.isNullOrBlank()) return
        val removed = synchronized(sent) { sent.remove(chatId) } != null
        if (removed) persistSent()
    }

    private fun persistSent() {
        val o = JSONObject()
        synchronized(sent) { sent.forEach { (k, v) -> o.put(k, v) } }
        sp?.edit()?.putString("sent", o.toString())?.apply()
    }

    // ------------------------------------------------------------------ Jarvis

    private const val JARVIS_PRIORITY =
        "These are the user's notes for normal chats, shared with Jarvis. Follow them where they fit; if one conflicts with the Jarvis guide above, the Jarvis guide wins."

    /** A section of the Jarvis guide (first message of a Jarvis chat): the built-in context and the user's Jarvis-enabled first-message entries. */
    fun jarvisGuideSection(): String? {
        val parts = mutableListOf<String>()
        if (_builtInEnabled.value) parts += "## AgentX app context (for you and every chat you start)\n" + builtInText("###")
        dev.agentx.i18n.LanguageManager.aiReplyContext()?.let { parts += it }
        val own = active().filter { it.forJarvis && !it.everyMessage }
        if (own.isNotEmpty()) parts += "## The user's own instructions\n$JARVIS_PRIORITY\n\n" + entriesBlock(own)
        return parts.takeIf { it.isNotEmpty() }?.joinToString("\n\n")
    }

    /** The user's Jarvis-enabled every-message entries, for the note in front of every Jarvis message. */
    fun jarvisEveryMessage(): String? {
        val own = active().filter { it.forJarvis && it.everyMessage }
        if (own.isEmpty()) return null
        return "user's standing instructions (the Jarvis rules win on conflict): " + own.joinToString(" | ") { e ->
            (if (e.title.isNotBlank()) "${e.title.trim()}: " else "") + e.text.trim().replace("\n", " ")
        }
    }

    /** Changes whenever what Jarvis' guide carries from here changes (the guide is then sent again). */
    fun jarvisFingerprint(): String = Integer.toHexString(((jarvisGuideSection() ?: "") + (jarvisEveryMessage() ?: "")).hashCode())

    /** The context for a chat Jarvis starts for a task: the built-in context and the user's Jarvis-enabled entries. */
    fun taskBody(): String? {
        val parts = mutableListOf<String>()
        if (_builtInEnabled.value) parts += "[AgentX app context: from the app, not the user. Follow it for this whole chat.]\n\n" + builtInText()
        dev.agentx.i18n.LanguageManager.aiReplyContext()?.let { parts += it }
        val own = active().filter { it.forJarvis }
        if (own.isNotEmpty()) parts += "## The user's own instructions\n" + entriesBlock(own)
        return parts.takeIf { it.isNotEmpty() }?.joinToString("\n\n")
    }

    /** A follow-up Jarvis sends to a task chat: the user's Jarvis-enabled every-message entries in front. */
    fun taskFollowUp(text: String): String {
        val own = active().filter { it.forJarvis && it.everyMessage }
        if (own.isEmpty()) return text
        return PromptExpansion.hidden("[The user's standing instructions, sent with every message]\n" + entriesBlock(own)) + text
    }
}
