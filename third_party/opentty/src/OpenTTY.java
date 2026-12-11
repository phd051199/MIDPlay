package midplay.opentty;

import javax.microedition.lcdui.*;
import javax.microedition.midlet.MIDlet;
import javax.microedition.media.control.*;
import javax.microedition.io.file.*;
import javax.microedition.media.*;
import javax.microedition.rms.*;
import javax.microedition.io.*;
import java.util.*;
import java.io.*;
// |
// OpenTTY embedded in MIDPlay (shares the host MIDlet display and lifecycle)
public class OpenTTY implements CommandListener {
    /** Optional bridge implemented by the host MIDlet. */
    public interface Host {
        boolean openSharedLink(String url);
        String getHostLanguage();
        boolean openExternalUrl(String url) throws ConnectionNotFoundException;
    }
    private static final String HOST_PROCESS = "2";
    private static final String HOST_NAME = "MIDPlay";
    // Kept in sync by res/swap_lite.sh so Lua need not load ELF at startup.
    public static final boolean ELF_LITE = false;
    // Behavior Settings
    public long uptime = System.currentTimeMillis();
    public boolean useCache = true, debug = false;
    // |
    // System Objects
    public int lastID = 1000, lastPid = 1, memory_size = 512;
    public Random random = new Random();
    public Runtime runtime = Runtime.getRuntime();
    public Object shell;
    // |
    public Hashtable attributes = new Hashtable(), fs = new Hashtable(), sys = new Hashtable(), exited = new Hashtable(), tmp = new Hashtable(), cacheLua = new Hashtable(), graphics = new Hashtable(), servers = new Hashtable(), globals = new Hashtable(), userID = new Hashtable();
    private Hashtable vfsFiles = new Hashtable();
    private boolean vfsReady = false;
    // OpenTTY's own release, kept apart from the host MIDlet's version. When
    // embedded in MIDPlay the JAD says 26.10, but every OpenTTY script and the
    // package sources expect 1.19 (http://opentty.fun/apps/1.19/).
    public static final String VERSION = "1.19";
    public static final String BUILD = "2026-1.19.1-04x66";
    public String username = read("/home/OpenRMS", globals), build = BUILD;
    // | (Boot Menu / chroot)
    public String chroot = "";
    public Vector bootEntries = null;
    private List bootList = null;
    private Form bootManual = null;
    // |
    // Graphics
    public Display display;
    public Displayable previous = null;
    public List taskMngr = null;
    private Vector taskMngrPids = null;
    // UID of the process that opened the task manager: Interrupt checks it
    // before signalling anyone, so a normal user cannot stop other users'
    // (or root's) processes.
    private int taskMngrUid = 1000;
    // |
    // Host lifecycle
    private final MIDlet host;
    private final Runnable exitHandler;
    private Displayable returnScreen;
    private Displayable lastScreen;
    private boolean resetting = false;

    public OpenTTY(MIDlet host, Runnable onExit) {
        this.host = host;
        this.exitHandler = onExit;
        this.display = Display.getDisplay(host);
    }

    /** Opens the terminal, booting when no real process is alive. */
    public void open() {
        if (!hasLiveScreen()) { resetSession(); loadBootMenu(); }
        else { resume(); }
    }

    public void pause() { }

    /** Leaves OpenTTY without killing its processes. */
    public void close() {
        if (!isLiveScreen(lastScreen)) { lastScreen = null; }
        Displayable current = display.getCurrent();
        if (current != taskMngr && isLiveScreen(current)) { lastScreen = current; }
        if (exitHandler != null) { exitHandler.run(); }
        else if (returnScreen != null) { display.setCurrent(returnScreen); }
    }

    /** Kills OpenTTY processes and returns to the host. Used when MIDPlay exits. */
    public void shutdown() {
        resetSession();
        close();
    }

    /**
     * Kills every process and drops transient session data without navigating the host. Used by
     * the htop subapp manager so the terminal can be rebooted later from scratch.
     */
    public void kill() {
        resetSession();
        attributes.clear();
        fs.clear();
        exited.clear();
        tmp.clear();
        cacheLua.clear();
        graphics.clear();
        servers.clear();
        globals.clear();
        userID.clear();
        vfsFiles.clear();
        vfsReady = false;
        taskMngr = null;
        taskMngrPids = null;
        bootEntries = null;
        bootList = null;
        bootManual = null;
        previous = null;
        lastScreen = null;
    }

    /** True when a non-host process still owns a visible screen. */
    public boolean hasLiveScreen() {
        for (Enumeration keys = sys.keys(); keys.hasMoreElements();) {
            String pid = (String) keys.nextElement();
            if (HOST_PROCESS.equals(pid)) { continue; }
            Process process = (Process) sys.get(pid);
            if (process != null && process.screen != null) { return true; }
        }
        return false;
    }

    /** True when the given screen is still owned by a non-host process. */
    public boolean isLiveScreen(Displayable screen) {
        if (screen == null || screen == returnScreen) { return false; }
        for (Enumeration keys = sys.keys(); keys.hasMoreElements();) {
            String pid = (String) keys.nextElement();
            if (HOST_PROCESS.equals(pid)) { continue; }
            Process process = (Process) sys.get(pid);
            if (process != null && process.screen == screen) { return true; }
        }
        return false;
    }

    public Displayable firstLiveScreen() {
        for (Enumeration keys = sys.keys(); keys.hasMoreElements();) {
            String pid = (String) keys.nextElement();
            if (HOST_PROCESS.equals(pid)) { continue; }
            Process process = (Process) sys.get(pid);
            if (process != null && process.screen != null) { return process.screen; }
        }
        return null;
    }

    /**
     * Called when a process releases its screen. Drops references to dead
     * screens and ends the session when no real process is left, so the next
     * open runs boot again instead of resuming a stale screen.
     */
    public void screenClosed(Displayable screen) {
        if (resetting) { return; }
        if (lastScreen == screen || !isLiveScreen(lastScreen)) { lastScreen = null; }
        if (previous == screen || !isLiveScreen(previous)) { previous = null; }
        if (!hasLiveScreen()) { endSession(); return; }
        if (screen != null && display.getCurrent() == screen) {
            Displayable target = firstLiveScreen();
            if (target != null) { display.setCurrent(target); }
        }
    }

    /** Ends the current session and returns to the host. */
    public void endSession() {
        resetSession();
        close();
    }

    /** Stops every non-host process and clears transient session state. */
    public void resetSession() {
        if (resetting) { return; }
        resetting = true;
        try {
            Process hostProcess = (Process) sys.get(HOST_PROCESS);
            Vector pids = new Vector();
            for (Enumeration keys = sys.keys(); keys.hasMoreElements();) {
                String pid = (String) keys.nextElement();
                if (!HOST_PROCESS.equals(pid)) { pids.addElement(pid); }
            }
            for (int i = 0; i < pids.size(); i++) {
                Process process = (Process) sys.get(pids.elementAt(i));
                if (process != null && process.elf != null) {
                    try { process.elf.kill(); } catch (Throwable e) { }
                }
            }
            sys.clear();
            exited.clear();
            // The host owns PID 2; the first guest process becomes 3.
            lastPid = Integer.parseInt(HOST_PROCESS);
            if (hostProcess == null) {
                hostProcess = new Process(this, HOST_NAME, "", "root", 0, HOST_PROCESS, new StringBuffer(), globals);
            }
            hostProcess.exited = false;
            hostProcess.screen = returnScreen;
            sys.put(HOST_PROCESS, hostProcess);
            lastScreen = null;
            previous = null;
            taskMngrPids = null;
            if (taskMngr != null) { taskMngr.deleteAll(); }
        } finally { resetting = false; }
    }

    /** Registers the host screen shown in the task manager and used on exit. */
    public void registerHostScreen(Displayable screen) {
        returnScreen = screen;
        if (lastPid < Integer.parseInt(HOST_PROCESS)) { lastPid = Integer.parseInt(HOST_PROCESS); }
        Process process = (Process) sys.get(HOST_PROCESS);
        if (process == null) {
            process = new Process(this, HOST_NAME, "", "root", 0, HOST_PROCESS, new StringBuffer(), globals);
            sys.put(HOST_PROCESS, process);
        }
        process.screen = screen;
    }

    private void resume() {
        if (isLiveScreen(lastScreen)) { display.setCurrent(lastScreen); }
        else {
            lastScreen = null;
            if (hasLiveScreen()) { showTaskManager(); }
            else { resetSession(); loadBootMenu(); }
        }
    }

    public String getAppProperty(String key) {
        // Scripts (init, pkg, xterm, sync, sudo, ...) read the OpenTTY release
        // through this key. Returning the host's 26.10 would make `pkg update`
        // ask for /apps/26.10/sources.lua, which does not exist.
        if ("MIDlet-Version".equals(key)) { return VERSION; }
        return host.getAppProperty(key);
    }

    public boolean platformRequest(String url) throws ConnectionNotFoundException {
        if (host instanceof Host && ((Host) host).openSharedLink(url)) { return false; }
        if (host instanceof Host) { return ((Host) host).openExternalUrl(url); }
        return host.platformRequest(url);
    }
    // |
    // | -=-=-=-=-=-=-=-=-=-=-
    // | (Boot Menu)
    public boolean loadBootMenu() {
        String cfg = read("/boot/grub.cfg", globals);

        int count = countBootEntries(cfg);
        if (count == 1) { Hashtable entry = parseBootEntry(cfg); cfg = null; bootEntry(entry); }
        else if (count > 1) { bootEntries = parseBootMenu(cfg); cfg = null; showBootMenu(); }
        else { cfg = null; bootEntry(null); }
        return true;
    }
    public int countBootEntries(String cfg) { int count = 0, at = 0; if (cfg == null) { return 0; } while ((at = cfg.indexOf("menuentry", at)) >= 0) { count++; at += 9; } return count; } 
    public Hashtable parseBootEntry(String cfg) {
        String title = null, root = null, init = null;
        if (cfg != null) {
            int m = cfg.indexOf("menuentry");
            if (m >= 0) {
                int brace = cfg.indexOf('{', m), close = brace < 0 ? cfg.length() : cfg.indexOf('}', brace);
                if (close < 0) { close = cfg.length(); }
                int q1 = cfg.indexOf('"', m);
                if (q1 >= 0 && (brace < 0 || q1 < brace)) {
                    int q2 = cfg.indexOf('"', q1 + 1);
                    if (q2 > q1) { title = cfg.substring(q1 + 1, q2); }
                }
                String body = (brace >= 0 && close > brace) ? cfg.substring(brace + 1, close) : "";
                String[] lines = split(body, '\n');
                for (int i = 0; i < lines.length; i++) {
                    String line = lines[i].trim();
                    if (line.length() == 0 || line.startsWith("#")) { continue; }
                    int eq = line.indexOf('=');
                    if (eq > 0) {
                        String key = line.substring(0, eq).trim(), val = replace(line.substring(eq + 1).trim(), "\"", "");
                        if (key.equals("root")) { root = val; }
                        else if (key.equals("init")) { init = val; }
                    }
                }
            }
        }
        if (title == null || title.length() == 0) { title = "OpenTTY"; }
        if (root == null || root.length() == 0) { root = "/"; }
        if (init == null || init.length() == 0) { init = "/bin/init"; }
        Hashtable entry = new Hashtable();
        entry.put("title", title);
        entry.put("root", root);
        entry.put("init", init);
        return entry;
    }
    public Vector parseBootMenu(String cfg) {
        Vector entries = new Vector();
        if (cfg == null || cfg.length() == 0) { return entries; }

        String[] lines = split(cfg, '\n');
        Hashtable cur = null;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.length() == 0 || line.startsWith("#")) { continue; }

            if (line.startsWith("set ")) { continue; }
            else if (line.startsWith("menuentry")) {
                int q1 = line.indexOf('"'), q2 = q1 >= 0 ? line.indexOf('"', q1 + 1) : -1;
                Hashtable entry = new Hashtable();
                entry.put("title", q1 >= 0 && q2 > q1 ? line.substring(q1 + 1, q2) : "OpenTTY");
                entry.put("root", "/");
                entry.put("init", "/bin/init");
                cur = entry;
                entries.addElement(cur);
            }
            else if (cur != null) {
                if (line.equals("}")) { cur = null; continue; }
                int eq = line.indexOf('=');
                if (eq > 0) {
                    String key = line.substring(0, eq).trim(), val = replace(line.substring(eq + 1).trim(), "\"", "");
                    if (key.equals("root")) { cur.put("root", val); }
                    else if (key.equals("init")) { cur.put("init", val.length() == 0 ? "/bin/init" : val); }
                }
            }
        }
        return entries;
    }
    public void showBootMenu() {
        bootList = new List("OpenTTY - Boot", List.IMPLICIT);
        bootList.addCommand(new Command("Boot", Command.OK, 1));
        bootList.addCommand(new Command("Manual Boot", Command.ITEM, 2));
        bootList.addCommand(new Command("Exit", Command.EXIT, 3));
        bootList.setSelectCommand(List.SELECT_COMMAND);
        bootList.setCommandListener(this);

        for (int i = 0; i < bootEntries.size(); i++) {
            Hashtable e = (Hashtable) bootEntries.elementAt(i);
            Object title = e.get("title");
            bootList.append(title != null ? (String) title : ("Entry " + i), null);
        }
        display.setCurrent(bootList);
    }
    public void showBootManual() {
        bootManual = new Form("OpenTTY - Manual Boot");
        bootManual.append(new TextField("Root", "/", 256, TextField.ANY));
        bootManual.append(new TextField("Init", "/bin/init", 256, TextField.ANY));
        bootManual.addCommand(new Command("Back", Command.BACK, 1));
        bootManual.addCommand(new Command("Boot", Command.OK, 2));
        bootManual.setCommandListener(this);
        display.setCurrent(bootManual);
    }
    public void bootSelect(int index) {
        if (bootList == null) { return; }

        if (bootEntries == null || bootEntries.size() == 0) { bootEntry(null); return; }
        if (index < 0 || index >= bootEntries.size()) { index = 0; }
        bootEntry(bootEntries.elementAt(index));
    }
    public void bootEntry(Object entry) {
        Hashtable e = entry instanceof Hashtable ? (Hashtable) entry : null;
        String root = e != null && e.get("root") != null ? (String) e.get("root") : "/";
        String init = e != null && e.get("init") != null ? (String) e.get("init") : "/bin/init";
        if (root == null || root.length() == 0) { root = "/"; }
        if (init == null || init.length() == 0) { init = "/bin/init"; }
        e = null;
        entry = null;
        if (root.equals("/") && init.equals("/bin/init")) { defaultBoot(root, init); }
        else { bootKernel(root, init); }
    }
    public void clearBoot() {
        if (bootEntries != null) { bootEntries.removeAllElements(); }
        if (bootList != null) { bootList.deleteAll(); bootList.setCommandListener(null); }
        if (bootManual != null) { bootManual.deleteAll(); bootManual.setCommandListener(null); }
        bootEntries = null;
        bootList = null;
        bootManual = null;
        System.gc();
    }
    private void defaultBoot(String root, String init) {
        boolean user = username.equals(""), pword = passwd().equals("");
        if (user || pword) {
            Form screen = new Form("OpenTTY - Login");
            screen.append(env(":: Create " + (user && pword ? "your credentials (user and password)" : user ? "an username" : "a password") + " to your account"));
            if (user) { screen.append(new TextField("Username", "", 256, TextField.ANY)); }
            if (pword) { screen.append(new TextField("Password", "", 256, TextField.ANY | TextField.PASSWORD)); }
            screen.addCommand(new Command("Login", Command.OK, 1));
            screen.addCommand(new Command("Exit", Command.SCREEN, 1));
            screen.setCommandListener(this);
            display.setCurrent(screen);
            clearBoot();
        } else { bootKernel(root, init); }
    }
    private void bootKernel(String root, String init) {
        try {
            restoreHomeDirs();
            String[] parts = splitArgs(init != null ? init : "");
            String program = parts.length > 0 ? parts[0] : init;
            Hashtable args = new Hashtable(); args.put(new Double(0), program);
            for (int i = 1; i < parts.length; i++) { args.put(new Double(i), parts[i]); }
            String r = (root == null || root.length() == 0) ? "/" : root;
            chroot = r.equals("/") ? "" : r;
            globals.put("PWD", "/home/"); globals.put("USER", "root"); globals.put("ROOT", r); globals.put("ALIAS", new Hashtable()); userID.put(username, new Integer(1000));
            // Real host name for `os.getenv("HOSTNAME")` (fetch, uname -n, xterm).
            attributes.put("HOSTNAME", hostName());

            Process proc = new Process(this, "init", program, "root", 0, "1", new StringBuffer(), globals);

            sys.put("1", proc); proc.lua.globals.put("arg", args); proc.handler = proc.lua.getKernel();
            proc.lua.currentSource = program;
            String code = read(program, globals);
            if (code == null || code.length() == 0) {
                Form screen = new Form("Boot Error");
                screen.append("init not found: " + program);
                screen.addCommand(new Command("Exit", Command.OK, 1));
                screen.setCommandListener(this);
                display.setCurrent(screen);
                return;
            }
            clearBoot();
            proc.lua.tokens = proc.lua.tokenize(code);

            while (proc.lua.peek().type != 0) { Object res = proc.lua.statement(globals); if (proc.lua.doreturn) { break; } }
        }
        catch (IllegalStateException e) { }
        catch (OutOfMemoryError e) {
            Form screen = new Form("SandBox");
            screen.append("Insufficient Memory");
            screen.append("Used Memory: " + ((runtime.totalMemory() / 1024) - (runtime.freeMemory())) + " KB\nFree Memory: " + (runtime.freeMemory() / 1024) + " KB\nTotal Memory: " + (runtime.totalMemory() / 1024) + "KB total");

            screen.addCommand(new Command("Exit", Command.OK, 1));
            screen.setCommandListener(this);
            display.setCurrent(screen);
        }
        catch (Throwable e) {
            Form screen = new Form(e instanceof Exception ? "SandBox" : "Kernel Panic");
            screen.append("An error occurred while OpenTTY tried to start!\n\nError: " + getCatch(e));
            screen.append(e instanceof Exception ? "If you tried to install a program in /bin/init it can be the error" : "Try to clear your data or update OpenTTY");

            screen.addCommand(new Command("Exit", Command.OK, 1));
            screen.setCommandListener(this);
            display.setCurrent(screen);
        }
    }
    private void logged() { Alert alert = new Alert("OpenTTY", "Reopen OpenTTY to access console", null, AlertType.INFO); alert.setTimeout(Alert.FOREVER); alert.addCommand(new Command("Exit", Command.EXIT, 1)); alert.setCommandListener(this); display.setCurrent(alert); }
    // | (Graphical Handler)
    public static Hashtable cloneScope(Hashtable src) {
        Hashtable dst = new Hashtable();
        for (Enumeration e = src.keys(); e.hasMoreElements();) { Object k = e.nextElement(); dst.put(k, src.get(k)); }
        return dst;
    }
    public void showTaskManager() { showTaskManager(1000); }
    // `callerUid` is the uid of the Lua/ELF process that asked for the task
    // manager; it owns the Interrupt permission check.
    public void showTaskManager(int callerUid) {
        taskMngrUid = callerUid;
        if (taskMngr == null) {
            taskMngr = new List("Running", List.IMPLICIT);
            taskMngr.addCommand(new Command("Back", Command.BACK, 1));
            taskMngr.addCommand(new Command("Interrupt", Command.STOP, 2));
            taskMngr.setSelectCommand(List.SELECT_COMMAND);
            taskMngr.setCommandListener(this);
        } else {
            taskMngr.deleteAll();
        }

        Displayable current = display.getCurrent();
        if (current != taskMngr) { previous = display.getCurrent(); }
        
        taskMngrPids = new Vector();
        for (Enumeration keys = sys.keys(); keys.hasMoreElements();) {
            String pid = (String) keys.nextElement();
            Process p = (Process) sys.get(pid);
            if (p != null && p.screen != null) {
                taskMngr.append((p.screen.getTitle()) + " [" + pid + "]", null);
                taskMngrPids.addElement(pid);
            }
        }

        display.setCurrent(taskMngr);
    }
    // Signal delivery shared by the task manager and the `sendsig` kernel
    // payload (/bin/kill): a process may only be signalled by its owner or by
    // root (0 = success, 13 = not permitted, 127 = no such process). SIGKILL
    // (9) terminates at once; every other signal runs the target's Lua
    // sighandler first. The handler is called with the signal number as its
    // only argument, the OpenTTY convention for a kill hook.
    public int sendSignal(String pid, String signal, int uid) {
        if (pid == null) { return 2; }
        Process process = (Process) sys.get(pid);
        if (process == null) { return 127; }
        if (process.uid != uid && uid != 0) { return 13; }

        if (!"9".equals(signal) && process.sighandler != null) {
            try { Vector args = new Vector(); args.addElement(signal); ((Lua.LuaFunction) process.sighandler).call(args); }
            catch (Throwable e) { }
        }

        Displayable dying = process.screen;
        if (process.elf != null) { process.elf.kill(); }
        else if (sys.containsKey(pid)) { sys.remove(pid); screenClosed(dying); }

        // Killing init ends the session, not the MIDlet: embedded OpenTTY
        // must hand the display back to the MIDPlay host.
        if ("9".equals(signal) && "1".equals(pid)) { endSession(); }
        return 0;
    }
    public void commandAction(Command c, Displayable d) {
        if (c.getLabel().equals("Exit")) { close(); }
        else if (d == taskMngr) {
            if (c.getLabel().equals("Back")) {
                if (!hasLiveScreen()) { endSession(); }
                else if (isLiveScreen(previous)) { display.setCurrent(previous); }
                else {
                    Displayable target = firstLiveScreen();
                    if (target != null) { display.setCurrent(target); }
                    else { endSession(); }
                }
            }
            else if (c.getLabel().equals("Interrupt")) {
                int sel = taskMngr.getSelectedIndex();
                if (sel >= 0 && sel < taskMngrPids.size()) {
                    String pid = (String) taskMngrPids.elementAt(sel);
                    if (HOST_PROCESS.equals(pid)) { return; }
                    // SIGTERM (15), not SIGKILL (9): the target's own
                    // sighandler runs first, so it can execute its kill hook.
                    int status = sendSignal(pid, "15", taskMngrUid);

                    if (status == 13) { notice("Interrupt", "Operation not permitted"); }
                    else if (status == 127) { notice("Interrupt", "No such process"); }
                    else { showTaskManager(taskMngrUid); }
                }
            }
            else if (c == List.SELECT_COMMAND) {
                int sel = taskMngr.getSelectedIndex();
                if (sel >= 0 && sel < taskMngrPids.size()) {
                    String pid = (String) taskMngrPids.elementAt(sel);
                    if (HOST_PROCESS.equals(pid)) { close(); return; }
                    Process p = (Process) sys.get(pid);
                    // Attaching to another user's screen would hand over its
                    // console (commands run with that process' uid), so the
                    // same owner/root rule as Interrupt applies.
                    if (p != null && p.screen != null) {
                        if (p.uid == taskMngrUid || taskMngrUid == 0) { display.setCurrent(p.screen); }
                        else { notice("Switch", "Operation not permitted"); }
                    }
                }
            }
        }
        else if (d == bootList) {
            if (c == List.SELECT_COMMAND || c.getLabel().equals("Boot")) {
                int sel = bootList.getSelectedIndex();
                if (sel >= 0) { bootSelect(sel); }
            }
            else if (c.getLabel().equals("Manual Boot")) { showBootManual(); }
        }
        else if (d == bootManual) {
            if (c.getLabel().equals("Back")) { showBootMenu(); }
            else if (c.getLabel().equals("Boot")) {
                String root = ((TextField) bootManual.get(0)).getString().trim();
                String init = ((TextField) bootManual.get(1)).getString().trim();
                if (root.length() == 0) { root = "/"; }
                if (init.length() == 0) { init = "/bin/init"; }
                Hashtable entry = new Hashtable();
                entry.put("root", root);
                entry.put("init", init);
                bootEntry(entry);
            }
        }
        else {
            int size = ((Form) d).size();
            if (size == 2) {
                TextField userquest = (TextField) ((Form) d).get(1);
                String value = userquest.getString().trim();
                if (value.equals("")) { warn("Login", "Missing Credentials!"); }
                else if (userquest.getLabel().equals("Username")) {
                    if (value.equals("root")) { warn("Login", "Invalid user name!"); }
                    else { writeRMS("OpenRMS", value.getBytes(), 1); username = value; logged(); }
                }
                else { writeRMS("OpenRMS", String.valueOf(value.hashCode()).getBytes(), 2); logged(); }
            } else {
                TextField userquest = (TextField) ((Form) d).get(1), pwquest = (TextField) ((Form) d).get(2);
                
                String user = userquest.getString().trim(), password = pwquest.getString().trim();
                if (user.equals("") || password.equals("")) { warn("Login", "Missing Credentials!"); }
                else if (user.equals("root")) { warn("Login", "Invalid user name!"); } 
                else {
                    writeRMS("OpenRMS", user.getBytes(), 1);
                    writeRMS("OpenRMS", String.valueOf(password.hashCode()).getBytes(), 2);
                    username = user;
                    logged();
                }
            }
        }
    }
    // |
    // Control Thread
    public OpenTTY getInstance() { return this; }
    public String getThreadName(Thread thr) { String name = thr.getName(); String[] generic = { "Thread-0", "Thread-1", "MIDletEventQueue", "main" }; for (int i = 0; i < generic.length; i++) { if (name.equals(generic[i])) { name = "MIDlet"; break; } } return name; }
    // |
    public static String passwd() { return loadRMS("OpenRMS", 2); }
    public static boolean passwd(String query) { return query != null && String.valueOf(query.hashCode()).equals(loadRMS("OpenRMS", 2)); }
    // |
    // String Utils
    // | (Get Command Parts)
    public String getCommand(String text) { int spaceIndex = text.indexOf(' '); if (spaceIndex == -1) { return text; } else { return text.substring(0, spaceIndex); } }
    public String getArgument(String text) { int spaceIndex = text.indexOf(' '); if (spaceIndex == -1) { return ""; } else { return text.substring(spaceIndex + 1).trim(); } }
    // | (Modify String)
    public String replace(String source, String target, String replacement) { if (target.length() == 0 || source.indexOf(target) < 0) { return source; } StringBuffer result = new StringBuffer(); int start = 0, end; while ((end = source.indexOf(target, start)) >= 0) { result.append(source.substring(start, end)); result.append(replacement); start = end + target.length(); } result.append(source.substring(start)); return result.toString(); }
    public String env(String text, Hashtable scope) { if (scope != null) { text = replace(text, "$PATH", (String) scope.get("PWD")); for (Enumeration keys = scope.keys(); keys.hasMoreElements();) { String key = (String) keys.nextElement(); text = replace(text, "$" + key, (String) scope.get(key)); } } return env(text); }
    public String env(String text) { text = replace(text, "$USER", username); for (Enumeration keys = attributes.keys(); keys.hasMoreElements();) { String key = (String) keys.nextElement(); text = replace(text, "$" + key, (String) attributes.get(key)); } text = replace(text, "$.", "$"); return escape(text); }
    // | (File contents only get `$VAR` expansion. `escape()` decodes `\n`,
    // | `\t`, `\\`, ... which corrupts any Lua source read with io.read /
    // | require (`"a\nb"` became a real newline, `"\\"` a lone backslash).)
    public String envVars(String text) { text = replace(text, "$USER", username); for (Enumeration keys = attributes.keys(); keys.hasMoreElements();) { String key = (String) keys.nextElement(); text = replace(text, "$" + key, (String) attributes.get(key)); } return replace(text, "$.", "$"); }
    public String escape(String text) { if (text.indexOf('\\') < 0 && text.indexOf('.') < 0) { return text; } text = replace(text, "\\n", "\n"); text = replace(text, "\\r", "\r"); text = replace(text, "\\t", "\t"); text = replace(text, "\\b", "\b"); text = replace(text, "\\\\", "\\"); text = replace(text, "\\.", "\\"); return text; }
    public String getCatch(Throwable e) { String message = e.getMessage(); return message == null || message.length() == 0 || message.equals("null") ? e.getClass().getName() : e.getClass().getName() + ": " + message; }
    // |
    public String getcontent(String file, Hashtable scope) { return file.startsWith("/") ? read(file, scope) : read(((String) scope.get("PWD")) + file, scope); }
    public String getpattern(String text) { return text.trim().startsWith("\"") && text.trim().endsWith("\"") ? text.substring(1, text.length() - 1) : text.trim(); } // replace(text, "\"", "")
    // | (Arrays)
    public String[] split(String content, char div) { Vector lines = new Vector(); int start = 0; for (int i = 0; i < content.length(); i++) { if (content.charAt(i) == div) { lines.addElement(content.substring(start, i)); start = i + 1; } } if (start < content.length()) { lines.addElement(content.substring(start)); } String[] result = new String[lines.size()]; lines.copyInto(result); return result; }
    public String[] splitArgs(String input) { Vector result = new Vector(); StringBuffer current = new StringBuffer(); boolean inDoubleQuotes = false, inSingleQuotes = false, escaped = false; for (int i = 0; i < input.length(); i++) { char c = input.charAt(i); if (escaped) { current.append(c); escaped = false; continue; } if (c == '\\') { if (inDoubleQuotes || inSingleQuotes) { escaped = true; } else { current.append(c); } continue; } if (c == '"' && !inSingleQuotes) { inDoubleQuotes = !inDoubleQuotes; current.append(c); continue; } if (c == '\'' && !inDoubleQuotes) { inSingleQuotes = !inSingleQuotes; current.append(c); continue; } if (c == ' ' && !inDoubleQuotes && !inSingleQuotes) { if (current.length() > 0) { result.addElement(current.toString()); current.setLength(0); } continue; } current.append(c); } if (current.length() > 0) { result.addElement(current.toString()); } String[] array = new String[result.size()]; for (int i = 0; i < result.size(); i++) { array[i] = getpattern((String) result.elementAt(i)); } return array; }
    // |
    // | (Generators)
    // Sequential PID allocation: each process gets the last PID + 1. The host
    // (when embedded) owns 2, so the first guest process starts at 3; a plain
    // OpenTTY starts at 2 because init is 1.
    public String genpid() {
        do { lastPid++; } while (lastPid < 1 || sys.containsKey(String.valueOf(lastPid)));
        return String.valueOf(lastPid);
    }
    // | (User Manager)
    public int getUserID(String user) { return user.equals("root") ? 0 : user.equals(username) ? 1000 : userID.containsKey(user) ? ((Integer) userID.get(user)).intValue() : -1; }
    public String getUser(int uid) { if (uid == 0) { return "root"; } else if (uid == 1000) { return username; } for (Enumeration keys = sys.keys(); keys.hasMoreElements();) { String user = (String) keys.nextElement(); Integer id = (Integer) userID.get(user); if (id.intValue() == uid) { return user; } } return null; }
    // | (Trackers)
    public String getpid(String name) { for (Enumeration KEYS = sys.keys(); KEYS.hasMoreElements();) { String PID = (String) KEYS.nextElement(); Process process = (Process) sys.get(PID); if (process != null && process.name != null && name != null && name.equals(process.name)) { return PID; } } return null; } 
    // |
    // | -=-=-=-=-=-=-=-=-=-=-
    // | (Window-Based Interfaces)
    public int warn(String title, String message) { if (message == null || message.length() == 0) { return 2; } Alert alert = new Alert(title, message, null, AlertType.WARNING); alert.setTimeout(Alert.FOREVER); display.setCurrent(alert); return 0; }
    // Short alert that returns to `next` by itself (warn() stays up forever
    // and would strand the task manager's selection).
    public int notice(String title, String message) { return notice(title, message, taskMngr); }
    public int notice(String title, String message, Displayable next) { if (message == null || message.length() == 0) { return 2; } Alert alert = new Alert(title, message, null, AlertType.WARNING); alert.setTimeout(2000); display.setCurrent(alert, next); return 0; }
    // |
    public void print(String message, Object stdout) { print(message, stdout, 1000, globals, true); }
    public void print(String message, Object stdout, int id, Hashtable scope) { print(message, stdout, id, scope, true); }
    public void print(String message, Object stdout, int id, Hashtable scope, boolean newLine) {
        String separator = newLine ? "\n" : "";
        if (stdout == null) { }
        else if (stdout instanceof StringItem) { String current = ((StringItem) stdout).getText(), output = current == null || current.length() == 0 ? message : current + separator + message; ((StringItem) stdout).setText(output); }
        else if (stdout instanceof StringBuffer) { ((StringBuffer) stdout).append(separator).append(message); }
        else if (stdout instanceof String) { String current = read((String) stdout, scope); write((String) stdout, (current == null || current.length() == 0 ? "" : current + separator) + message, 1000, scope); }
        else if (stdout instanceof OutputStream) { try { ((OutputStream) stdout).write((message + separator).getBytes()); ((OutputStream) stdout).flush(); } catch (Exception e) { } }
    }
    // |
    // | -=-=-=-=-=-=-=-=-=-=-
    // API 003 - File System
    // | (Read) 
    public InputStream getInputStream(String filename, Hashtable scope) throws Exception {
        if ((filename = redirect(solvepath(filename, scope))).startsWith("/home/")) {
            // Direct children of /home are plain record stores (that is what
            // `ls /home` lists); anything inside a /home folder lives in the
            // paged VFS stores, because a record store name cannot hold '/'.
            if (!isHomeRootEntry(filename)) {
                byte[] page = readVfsFile(filename);
                return page == null ? null : new ByteArrayInputStream(page);
            }

            RecordStore rs = null;
            try {
                rs = RecordStore.openRecordStore(filename.substring(6), false);
                if (rs.getNumRecords() > 0) { return new ByteArrayInputStream(rs.getRecord(1)); }
            } finally { if (rs != null) { rs.closeRecordStore(); } }

            return null;
        } 
        else if (filename.startsWith("/mnt/")) { return ((FileConnection) Connector.open("file:///" + filename.substring(5), Connector.READ)).openInputStream(); } 
        else if (filename.startsWith("/tmp/")) { return tmp.containsKey(filename = filename.substring(5)) ? new ByteArrayInputStream((byte[]) tmp.get(filename)) : null; } 
        else {
            if (filename.startsWith("/dev/")) {
                filename = filename.substring(5);
                String content = filename.equals("random") ? String.valueOf(random.nextInt(256)) : filename.equals("stdin") ? "" : filename.equals("stdout") ? "" : filename.equals("null") ? "\r" : filename.equals("zero") ? "\0" : null;
                if (content != null) { return new ByteArrayInputStream(content.getBytes("UTF-8")); }

                filename = "/dev/" + filename;
            }
            else if (filename.startsWith("/bin/") || filename.startsWith("/etc/") || filename.startsWith("/lib/") || filename.startsWith("/root/") || filename.startsWith("/boot/")) {
                if (filename.startsWith("/root/") && !isRootCaller(scope)) { return null; }
                String full = filename;
                int slash = filename.lastIndexOf('/');
                String dir = slash < 0 ? filename : filename.substring(0, slash + 1);
                String name = slash < 0 ? filename : filename.substring(slash + 1);
                if (vfsDirIndex(dir) != -1) {
                    byte[] content = readVfsFile(full);
                    if (content != null) { return new ByteArrayInputStream(content); }
                }
                filename = full;
            }
            else if (filename.startsWith("/proc/")) {
                String content = readProc(filename, getCallerUid(scope));
                if (content != null) { return new ByteArrayInputStream(content.getBytes("UTF-8")); }
                filename = "/proc/" + filename.substring(6);
            }

            InputStream is = getClass().getResourceAsStream(filename);
            return is;
        }
    }
    public Image readImg(String filename, Hashtable scope) { try { InputStream is = getInputStream(filename, scope); Image img = Image.createImage(is); is.close(); return img; } catch (Exception e) { return Image.createImage(16, 16); } }
    // Host name reported by fetch, the xterm prompt and gethostname(): a name the
    // user set in /etc/hostname wins, otherwise the real machine name published
    // by the desktop shim (-Dopentty.hostname), otherwise the seed "localhost"
    // (a phone has no host name of its own).
    public String hostName() { return hostName(globals); }
    public String hostName(Hashtable scope) {
        String name = read("/etc/hostname", scope);
        name = name == null ? "" : name.trim();
        if (name.length() > 0 && !name.equals("localhost")) { return name; }
        String real = System.getProperty("opentty.hostname");
        if (real != null && real.length() > 0) { return real; }
        return name.length() > 0 ? name : "localhost";
    }
    public String read(String filename, Hashtable scope) {
        try {
            InputStream is = getInputStream(filename, scope);
            if (is == null) { return ""; }
            
            InputStreamReader reader = new InputStreamReader(is, "UTF-8");
            StringBuffer sb = new StringBuffer();
            int ch;
            while ((ch = reader.read()) != -1) { sb.append((char) ch); }
            reader.close();
            is.close();
            
            return filename.startsWith("/home/") ? sb.toString() : envVars(sb.toString());
        } catch (Exception e) { return ""; }
    }
    public String read(InputStream in, int chunkSize, boolean consume) {
        try {
            if (in == null) { return ""; }
            // A negative chunk size means "read the whole stream": /bin/lua and
            // the lua runtime use io.read(handle, -1) for that.
            if (chunkSize < 0) { consume = true; }
            if (consume) {
                InputStreamReader reader = new InputStreamReader(in, "UTF-8");
                StringBuffer sb = new StringBuffer();
                int ch;
                while ((ch = reader.read()) != -1) { sb.append((char) ch); }
                reader.close();
                
                return sb.toString();
            } else {
                byte[] buffer = new byte[chunkSize];
                int bytesRead = in.read(buffer, 0, chunkSize);
                if (bytesRead == -1) { return ""; }

                return new String(buffer, 0, bytesRead, "UTF-8");
            }
        } catch (Exception e) { return ""; }
    }
    public static String loadRMS(String filename, int index) { String result = ""; RecordStore RMS = null; try { RMS = RecordStore.openRecordStore(filename, true); if (RMS.getNumRecords() >= index) { byte[] data = RMS.getRecord(index); if (data != null) { result = new String(data); } } } catch (RecordStoreException e) { } try { if (RMS != null) { RMS.closeRecordStore(); } } catch (RecordStoreException e) { } return result; }
    // | (Write)
    public int write(String filename, String data, int id, Hashtable scope) { return write(filename, data.getBytes(), id, scope); }
    public int write(String filename, byte[] data, int id, Hashtable scope) {
        if ((filename = redirect(solvepath(filename, scope))) == null || filename.length() == 0) { return 2; } 
        else if (filename.startsWith("/mnt/")) { FileConnection fs = null; OutputStream out = null; try { fs = (FileConnection) Connector.open("file:///" + filename.substring(5), Connector.READ_WRITE); if (!fs.exists()) { fs.create(); } out = fs.openOutputStream(); out.write(data); out.flush(); } catch (Exception e) { return (e instanceof SecurityException) ? 13 : 1; } finally { try { if (out != null) { out.close(); } } catch (Exception e) { } try { if (fs != null) { fs.close(); } } catch (Exception e) { } } } 
        else if (filename.startsWith("/home/")) {
            String rel = filename.substring(6);
            if (rel.length() == 0 || rel.endsWith("/")) { return 2; }

            if (rel.indexOf('/') < 0) {
                // A folder is an empty record store: writing into it would turn
                // the marker into a file.
                if (homeStoreIsDirectory(rel)) { return 21; }
                return writeRMS(rel, data, 1);
            }

            String parent = filename.substring(0, filename.lastIndexOf('/'));
            if (!isHomeDirectory(parent)) { return 127; }
            return writeVfsFile(filename, data);
        } 
        else if (filename.startsWith("/bin/") || filename.startsWith("/etc/") || filename.startsWith("/lib/") || filename.startsWith("/root/") || filename.startsWith("/boot/")) {
            String full = filename;
            int slash = filename.lastIndexOf('/');
            String dir = slash < 0 ? filename : filename.substring(0, slash + 1);
            String name = slash < 0 ? filename : filename.substring(slash + 1);
            int index = vfsDirIndex(dir);

            if (name.equals("") || index == -1) { return 2; } 
            else if (id != 0) { return 13; }
            else {
                if (index >= 6) { registerVfsDir(dir); }
                int result = writeVfsFile(full, data);
                return result;
            }
        }
        else if (filename.startsWith("/dev/")) { if ((filename = filename.substring(5)).equals("")) { return 2; } else if (filename.equals("null")) { } else { return 5; } }
        else if (filename.startsWith("/tmp/")) { if ((filename = filename.substring(5)).equals("")) { return 2; } else { tmp.put(filename, data); } }
        else if (filename.startsWith("/")) { return 5; }
        
        return 0; 
    }
    public int writeRMS(String filename, byte[] data, int index) { try { RecordStore CONN = RecordStore.openRecordStore(filename, true); while (CONN.getNumRecords() < index) { CONN.addRecord("".getBytes(), 0, 0); } CONN.setRecord(index, data, 0, data.length); if (CONN != null) { CONN.closeRecordStore(); } } catch (Exception e) { return 1; } return 0; }
    public int deleteFile(String filename, int id, Hashtable scope) { 
        if ((filename = redirect(solvepath(filename, scope))) == null || filename.length() == 0) { return 2; } 
        else if (filename.startsWith("/home/")) { 
            String rel = filename.substring(6);
            while (rel.length() > 0 && rel.endsWith("/")) { rel = rel.substring(0, rel.length() - 1); }
            if (rel.length() == 0) { return 2; }
            if (rel.equals("OpenRMS")) { return 13; } 

            String target = "/home/" + rel;
            if (fs.containsKey(target + "/")) { return removeVirtualDir(target); }

            if (rel.indexOf('/') >= 0) {
                int vfsStatus = deleteVfsFile(target);
                return vfsStatus == 5 ? 127 : vfsStatus;
            }

            int status;
            try { RecordStore.deleteRecordStore(rel); status = 0; }
            catch (RecordStoreNotFoundException e) { status = 127; }
            catch (Exception e) { status = 1; }
            return status;
        }
        else if (filename.startsWith("/mnt/")) { 
            try { 
                FileConnection CONN = (FileConnection) Connector.open("file:///" + filename.substring(5), Connector.READ_WRITE); 
                if (CONN.exists()) { CONN.delete(); } 
                else { return 127; } 
                
                CONN.close(); 
            } 
            catch (Exception e) { return e instanceof SecurityException ? 13 : 1; } 
        }
        else if (filename.startsWith("/bin/") || filename.startsWith("/etc/") || filename.startsWith("/lib/") || filename.startsWith("/root/") || filename.startsWith("/boot/")) {
            String full = filename;
            int slash = filename.lastIndexOf('/');
            String dir = slash < 0 ? filename : filename.substring(0, slash + 1);
            String name = slash < 0 ? filename : filename.substring(slash + 1);
            if (name.equals("")) { return 2; }
            if (id != 0) { return 13; }

            String subdir = dir + name + "/";
            if (fs.containsKey(subdir)) {
                clearVfsDirectory(subdir);
                fs.remove(subdir);
                Vector struct = (Vector) fs.get(dir);
                if (struct != null) { struct.removeElement(name + "/"); }
                unpersistVfsMount(subdir);
                return 0;
            }

            int index = vfsDirIndex(dir);
            if (index == -1) { return 5; }
            int result = deleteVfsFile(full);
            return result;
        }
        else if (filename.startsWith("/tmp/")) {
            filename = filename.substring(5);
            if (filename.equals("")) { }
            else if (fs.containsKey("/tmp/" + filename + "/")) { return removeVirtualDir("/tmp/" + filename); }
            else if (tmp.containsKey(filename)) { tmp.remove(filename); }
            else { return 127; }
        }
        else if (filename.startsWith("/")) { return 5; }
        
        return 0; 
    }
    // | (VFS Store Index)
    private static final int VFS_HASH_MOD = 97, VFS_RESERVED = 9;
    private static final int VFS_INDEX_RECORD = 3;
    private static final String VFS_STORE_PREFIX = "OpenRMS-", VFS_PROTECTED_RECORD = "System file not modify";
    private int vfsWriteStore = 2;
    public int vfsDirIndex(String dir) {
        while (dir.length() > 1 && dir.endsWith("/")) { dir = dir.substring(0, dir.length() - 1); }
        if (dir.equals("/bin")) { return 3; }
        else if (dir.equals("/lib")) { return 4; }
        else if (dir.equals("/etc")) { return 5; }
        else if (dir.equals("/root")) { return 6; }
        else if (dir.equals("/boot")) { return 7; }
        else if (dir.equals("/dev") || dir.equals("/proc") || dir.equals("/tmp") || dir.equals("/home") || dir.equals("/mnt")) { return -1; }
        else if (dir.startsWith("/bin/") || dir.startsWith("/lib/") || dir.startsWith("/etc/") || dir.startsWith("/root/") || dir.startsWith("/boot/") || dir.startsWith("/home/")) {
            int h = dir.hashCode();
            if (h < 0) { h = -h; }
            return VFS_RESERVED + (h % VFS_HASH_MOD);
        }
        return -1;
    }
    // | (/home entries: `<name>` is a plain record store. A store with no
    // |  records is a folder (mkdir creates it empty; files always keep record
    // |  1), and everything inside a folder uses the paged stores above.)
    public boolean isHomeRootEntry(String path) {
        if (path == null || !path.startsWith("/home/")) { return false; }
        return path.indexOf('/', 6) < 0;
    }
    public boolean homeEntryExists(String name) {
        RecordStore rs = null;
        boolean exists = false;
        try { rs = RecordStore.openRecordStore(name, false); exists = true; }
        catch (Exception e) { exists = false; }
        finally { try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception e) { } }
        return exists;
    }
    public boolean homeStoreIsDirectory(String name) {
        RecordStore rs = null;
        boolean directory = false;
        try { rs = RecordStore.openRecordStore(name, false); directory = rs.getNumRecords() == 0; }
        catch (Exception e) { directory = false; }
        finally { try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception e) { } }
        return directory;
    }
    public boolean isHomeDirectory(String path) {
        if (path == null || !path.startsWith("/home/")) { return false; }
        String dir = path;
        while (dir.length() > 1 && dir.endsWith("/")) { dir = dir.substring(0, dir.length() - 1); }
        if (dir.equals("/home") || dir.length() <= 6) { return false; }
        if (fs.containsKey(dir + "/")) { return true; }
        return isHomeRootEntry(dir) && homeStoreIsDirectory(dir.substring(6));
    }
    // | (Empty record stores under /home are folders: mount them again at boot
    // |  so `ls`/`cd` work after a restart. Nested folders come from /etc/vfs.conf.)
    public void restoreHomeDirs() {
        if (!fs.containsKey("/home/")) { Vector home = new Vector(); home.addElement(".."); fs.put("/home/", home); }

        String[] stores = null;
        try { stores = RecordStore.listRecordStores(); } catch (Exception e) { stores = null; }
        if (stores == null) { return; }

        for (int i = 0; i < stores.length; i++) {
            String name = stores[i];
            if (name == null || name.startsWith("OpenRMS") || name.indexOf('/') >= 0) { continue; }
            if (homeStoreIsDirectory(name)) { mountDirPath("/home/" + name + "/"); }
        }
    }
    // | (Writable directories: /tmp is RAM, /home is RMS-backed. Both are
    // |  listed through `fs` like the VFS mounts so cd/ls/rm work on them.)
    public int makeVirtualDir(String dir, int id) {
        if (dir == null || dir.length() == 0) { return 2; }
        while (dir.length() > 1 && dir.endsWith("/")) { dir = dir.substring(0, dir.length() - 1); }
        String key = dir + "/";

        if (fs.containsKey(key)) { return 128; }
        if (dir.startsWith("/tmp/")) {
            String rel = dir.substring(5);
            if (rel.length() == 0) { return 2; }
            if (tmp.containsKey(rel)) { return 128; }
            mountDirPath(key);
            return 0;
        }
        if (dir.startsWith("/home/")) {
            String rel = dir.substring(6);
            if (rel.length() == 0) { return 2; }

            // Nested folders are paged like the /bin subs: only /home/<name>
            // itself keeps a plain record store.
            if (rel.indexOf('/') >= 0) {
                String parent = dir.substring(0, dir.lastIndexOf('/'));
                if (!isHomeDirectory(parent)) { return 127; }
                if (fs.containsKey(key)) { return 128; }
                registerVfsDir(key);
                return 0;
            }

            if (fs.containsKey(key) || homeEntryExists(rel)) { return 128; }

            // An empty record store marks the folder: files always keep record
            // 1, and `ls /home` lists the marker with listRecordStores().
            // No `return` inside a try/finally: the MIDP preverifier fails on it.
            RecordStore rs = null;
            int status = 0;
            try { rs = RecordStore.openRecordStore(rel, true); }
            catch (Exception e) { status = 1; }
            if (rs != null) { try { rs.closeRecordStore(); } catch (Exception e) { } }
            if (status != 0) { return status; }

            mountDirPath(key);
            return 0;
        }
        return 5;
    }
    public void mountDirPath(String dir) {
        if (dir == null || !dir.startsWith("/") || !dir.endsWith("/") || dir.length() <= 1) { return; }
        if (!fs.containsKey(dir)) { Vector self = new Vector(); self.addElement(".."); fs.put(dir, self); }

        int base = dir.lastIndexOf('/', dir.length() - 2);
        String parent = base <= 0 ? "/" : dir.substring(0, base + 1);
        if (base > 0 && !fs.containsKey(parent)) {
            if (parent.equals("/tmp/") || parent.equals("/home/")) { Vector p = new Vector(); p.addElement(".."); fs.put(parent, p); }
            else { mountDirPath(parent); }
        }
        Vector struct = (Vector) fs.get(parent);
        if (struct != null) {
            String entry = dir.substring(dir.lastIndexOf('/', dir.length() - 2) + 1);
            // /home children are listed by their record store name; adding the
            // "name/" form here would print every folder twice in `ls /home`.
            if (!parent.equals("/home/") && !struct.contains(entry)) { struct.addElement(entry); }
        }
    }
    public int removeVirtualDir(String dir) {
        if (dir == null || dir.length() == 0) { return 2; }
        while (dir.length() > 1 && dir.endsWith("/")) { dir = dir.substring(0, dir.length() - 1); }
        String key = dir + "/";
        if (!fs.containsKey(key)) { return 127; }

        if (dir.startsWith("/tmp/")) {
            String prefix = dir.substring(5) + "/";
            Vector dead = new Vector();
            for (Enumeration e = tmp.keys(); e.hasMoreElements();) { String k = (String) e.nextElement(); if (k.startsWith(prefix)) { dead.addElement(k); } }
            for (int i = 0; i < dead.size(); i++) { tmp.remove(dead.elementAt(i)); }
        } else if (dir.startsWith("/home/")) {
            // Contents live in the paged stores; the folder itself is the empty
            // record store that `ls /home` lists.
            Vector mounts = new Vector();
            for (Enumeration e = fs.keys(); e.hasMoreElements();) { String k = (String) e.nextElement(); if (k.startsWith(key) && k.endsWith("/")) { mounts.addElement(k); } }

            clearVfsDirectory(key);
            for (int i = 0; i < mounts.size(); i++) { unpersistVfsMount((String) mounts.elementAt(i)); }

            String rel = dir.substring(6);
            if (rel.indexOf('/') < 0 && homeStoreIsDirectory(rel)) { try { RecordStore.deleteRecordStore(rel); } catch (Exception e) { } }
        }

        Vector nested = new Vector();
        for (Enumeration e = fs.keys(); e.hasMoreElements();) { String k = (String) e.nextElement(); if (k.startsWith(key)) { nested.addElement(k); } }
        for (int i = 0; i < nested.size(); i++) { fs.remove(nested.elementAt(i)); }
        fs.remove(key);

        int base = key.lastIndexOf('/', key.length() - 2);
        if (base > 0) {
            Vector parent = (Vector) fs.get(key.substring(0, base + 1));
            if (parent != null) { parent.removeElement(dir.substring(dir.lastIndexOf('/') + 1) + "/"); }
        }
        return 0;
    }
    private void loadVfs() {
        if (vfsReady) { return; }
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore("OpenRMS", true);
            while (rs.getNumRecords() < VFS_INDEX_RECORD) { rs.addRecord(new byte[0], 0, 0); }
            String index = new String(rs.getRecord(VFS_INDEX_RECORD));
            if (!index.startsWith("VFS3\n")) {
                rs.closeRecordStore(); rs = null;
                index = loadExternalVfsIndex();
                if (index != null && index.startsWith("VFS3\n")) {
                    rs = RecordStore.openRecordStore("OpenRMS", true);
                    byte[] data = index.getBytes(); rs.setRecord(VFS_INDEX_RECORD, data, 0, data.length);
                    rs.closeRecordStore(); rs = null;
                    try { RecordStore.deleteRecordStore("OpenRMS-VFS"); } catch (Exception e) { }
                } else { migrateLegacyVfs(); }
            }
            if (index != null && index.startsWith("VFS3\n")) { loadVfsIndex(index); }
            else { rs = RecordStore.openRecordStore("OpenRMS", true); index = new String(rs.getRecord(VFS_INDEX_RECORD)); loadVfsIndex(index); }
            vfsReady = true;
        } catch (Exception e) { }
        finally { try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception e) { } }
    }
    private String loadExternalVfsIndex() {
        String result = null;
        RecordStore rs = null;
        try { rs = RecordStore.openRecordStore("OpenRMS-VFS", false); if (rs.getNumRecords() > 0) { result = new String(rs.getRecord(1)); } }
        catch (Exception e) { }
        if (rs != null) { try { rs.closeRecordStore(); } catch (Exception e) { } }
        return result;
    }
    private void loadVfsIndex(String index) {
        if (index == null || !index.startsWith("VFS3\n")) { return; }
        String[] lines = split(index, '\n');
        for (int i = 1; i < lines.length; i++) {
            int tab = lines[i].lastIndexOf('\t'), previous = tab < 0 ? -1 : lines[i].lastIndexOf('\t', tab - 1);
            if (previous > 0) { try { vfsFiles.put(lines[i].substring(0, previous), lines[i].substring(previous + 1, tab) + "\t" + Integer.parseInt(lines[i].substring(tab + 1))); int store = Integer.parseInt(lines[i].substring(previous + 1, tab).substring(VFS_STORE_PREFIX.length())); if (store > vfsWriteStore) { vfsWriteStore = store; } } catch (Exception e) { } }
        }
    }
    private void migrateLegacyVfs() throws Exception {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore("OpenRMS", false);
            int oldCount = rs.getNumRecords();
        String[] dirs = { "/bin/", "/lib/", "/etc/", "/root/", "/boot/" };
        int[] records = { 3, 4, 5, 6, 7 };
            for (int i = 0; i < dirs.length; i++) { migrateLegacyVfsPage(rs, dirs[i], records[i]); }
            String cfg = legacyVfsFile(rs, "/etc/vfs.conf", 5);
        if (cfg != null) {
            String[] mounts = split(cfg, '\n');
                for (int i = 0; i < mounts.length; i++) { String dir = mounts[i].trim(); if (dir.length() > 0) { if (!dir.endsWith("/")) { dir += "/"; } migrateLegacyVfsPage(rs, dir, vfsDirIndex(dir)); } }
            }
        } catch (RecordStoreNotFoundException e) { }
        finally { try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception e) { } }
    }
    private String legacyVfsFile(RecordStore rs, String path, int record) throws Exception {
        if (record < 3 || record > rs.getNumRecords()) { return null; }
        String page = new String(rs.getRecord(record));
        int start = page.indexOf("[\1BEGIN:" + path.substring(path.lastIndexOf('/') + 1) + "\1]");
        if (start < 0) { return null; }
        int dataStart = page.indexOf('\n', start), dataEnd = page.indexOf("[\1END\1]", start);
        if (dataStart < 0 || dataEnd < 0) { return null; }
        String body = page.substring(dataStart + 1, dataEnd).trim();
        return body.startsWith("[B64]") ? new String(decodeBase64(body.substring(5))) : body;
    }
    private void migrateLegacyVfsPage(RecordStore rs, String dir, int record) throws Exception {
        if (record < 3 || record > rs.getNumRecords()) { return; }
        String page = new String(rs.getRecord(record)); int at = 0;
        while ((at = page.indexOf("[\1BEGIN:", at)) >= 0) {
            int nameEnd = page.indexOf("\1]", at); if (nameEnd < 0) { break; }
            int dataStart = page.indexOf('\n', nameEnd), dataEnd = page.indexOf("[\1END\1]", nameEnd);
            if (dataStart < 0 || dataEnd < 0) { break; }
            String name = page.substring(at + 8, nameEnd), body = page.substring(dataStart + 1, dataEnd).trim();
            byte[] data = body.startsWith("[B64]") ? decodeBase64(body.substring(5)) : body.getBytes();
            if (data != null) { addVfsFile(dir + name, data); }
            at = dataEnd + 8;
        }
    }
    private void prepareVfsStore(RecordStore rs) throws Exception { if (rs.getNumRecords() == 0) { byte[] marker = VFS_PROTECTED_RECORD.getBytes(); rs.addRecord(marker, 0, marker.length); } }
    private boolean addVfsFile(String path, byte[] data) {
        int store = vfsWriteStore;
        while (true) {
            RecordStore rs = null;
            int records = -1;
            try {
                rs = RecordStore.openRecordStore(VFS_STORE_PREFIX + store, true);
                records = rs.getNumRecords();
                prepareVfsStore(rs);
                int record = rs.addRecord(data, 0, data.length);
                vfsFiles.put(path, VFS_STORE_PREFIX + store + "\t" + record);
                vfsWriteStore = store;
                rs.closeRecordStore();
                return true;
            } catch (Exception e) {
                try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception ignored) { }
                if (!(e instanceof RecordStoreFullException) || records == 0) { return false; }
                store++;
                vfsWriteStore = store;
            }
        }
    }
    private String[] vfsLocation(String path) { String location = (String) vfsFiles.get(path); return location == null ? null : split(location, '\t'); }
    private void saveVfsIndex() throws Exception { RecordStore rs = null; try { rs = RecordStore.openRecordStore("OpenRMS", true); StringBuffer out = new StringBuffer("VFS3\n"); for (Enumeration e = vfsFiles.keys(); e.hasMoreElements();) { String path = (String) e.nextElement(); out.append(path).append('\t').append(vfsFiles.get(path)).append('\n'); } byte[] data = out.toString().getBytes(); rs.setRecord(VFS_INDEX_RECORD, data, 0, data.length); } finally { try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception e) { } } }
    public byte[] readVfsFile(String path) {
        RecordStore rs = null;
        try {
            loadVfs();
            String[] location = vfsLocation(path);
            if (location == null || location.length != 2) { return null; }
            rs = RecordStore.openRecordStore(location[0], false);
            byte[] data = rs.getRecord(Integer.parseInt(location[1]));
            rs.closeRecordStore();
            return data;
        } catch (Exception e) {
            try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception ignored) { }
            return null;
        }
    }
    public int writeVfsFile(String path, byte[] data) {
        RecordStore rs = null;
        try {
            loadVfs();
            String[] location = vfsLocation(path);
            if (location == null) { if (!addVfsFile(path, data)) { return 1; } }
            else {
                rs = RecordStore.openRecordStore(location[0], false);
                try { rs.setRecord(Integer.parseInt(location[1]), data, 0, data.length); }
                catch (RecordStoreFullException e) { rs.closeRecordStore(); rs = null; if (!addVfsFile(path, data)) { return 1; } }
            }
            saveVfsIndex();
            return 0;
        } catch (Exception e) {
            try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception ignored) { }
            return 1;
        }
    }
    public int deleteVfsFile(String path) {
        RecordStore rs = null;
        try {
            loadVfs();
            String[] location = vfsLocation(path);
            if (location == null || location.length != 2) { return 5; }
            rs = RecordStore.openRecordStore(location[0], false);
            rs.setRecord(Integer.parseInt(location[1]), new byte[0], 0, 0);
            vfsFiles.remove(path);
            saveVfsIndex();
            rs.closeRecordStore();
            return 0;
        } catch (Exception e) {
            try { if (rs != null) { rs.closeRecordStore(); } } catch (Exception ignored) { }
            return 1;
        }
    }
    public void clearVfsDirectory(String dir) { loadVfs(); Vector paths = new Vector(); for (Enumeration e = vfsFiles.keys(); e.hasMoreElements();) { String path = (String) e.nextElement(); if (path.startsWith(dir)) { paths.addElement(path); } } for (int i = 0; i < paths.size(); i++) { deleteVfsFile((String) paths.elementAt(i)); } }
    public Vector listVfsFiles(String dir) { loadVfs(); Vector out = new Vector(); for (Enumeration e = vfsFiles.keys(); e.hasMoreElements();) { String path = (String) e.nextElement(); if (path.startsWith(dir)) { String rest = path.substring(dir.length()); if (rest.indexOf('/') < 0) { out.addElement(rest); } } } return out; }
    public void registerVfsDir(String dir) {
        mountVfsDir(dir);
        if (dir != null && dir.startsWith("/") && dir.endsWith("/") && dir.lastIndexOf('/', dir.length() - 2) > 0) { persistVfsMount(dir); }
    }
    public void mountVfsDir(String dir) {
        if (dir == null || !dir.startsWith("/") || !dir.endsWith("/")) { return; }
        if (!fs.containsKey(dir)) { Vector self = new Vector(); self.addElement(".."); fs.put(dir, self); }

        int base = dir.lastIndexOf('/', dir.length() - 2);
        if (base <= 0) { return; }

        String parent = dir.substring(0, base + 1);
        Vector struct = (Vector) fs.get(parent);
        if (struct == null) { mountVfsDir(parent); struct = (Vector) fs.get(parent); }
        if (struct != null) {
            String entry = dir.substring(base + 1, dir.length() - 1) + "/";
            if (!struct.contains(entry)) { struct.addElement(entry); }
        }
    }
    public void persistVfsMount(String dir) {
        try {
            String mount = dir.trim();
            String cfg = read("/etc/vfs.conf", globals);
            if (cfg.indexOf(mount) == -1) { write("/etc/vfs.conf", cfg.length() == 0 ? mount : cfg + "\n" + mount, 0, globals); }
        } catch (Exception e) { }
    }
    public void unpersistVfsMount(String dir) {
        try {
            String mount = dir.trim();
            String cfg = read("/etc/vfs.conf", globals);
            if (cfg.indexOf(mount) != -1) {
                String out = replace(cfg, "\n" + mount, "");
                out = replace(out, mount, "");
                write("/etc/vfs.conf", out, 0, globals);
            }
        } catch (Exception e) { }
    }
    public void restoreVfsMounts() {
        try {
            String cfg = read("/etc/vfs.conf", globals);
            if (cfg == null || cfg.length() == 0) { return; }
            String[] lines = split(cfg, '\n');
            for (int i = 0; i < lines.length; i++) {
                String d = lines[i].trim();
                if (d.length() == 0) { continue; }
                if (!d.endsWith("/")) { d = d + "/"; }
                mountVfsDir(d);
            }
        } catch (Exception e) { }
    }
    public boolean isRootCaller(Hashtable scope) { return getCallerUid(scope) == 0; }
    // The scope keeps the real numeric uid under "_UID" (set by the Lua
    // interpreter whenever a process/uid is created or changed). "USER" stays
    // the login name for whoami/labels, but permission checks must follow the
    // uid: a shell started as root but named "lima" must still read /proc/1.
    public int getCallerUid(Hashtable scope) {
        try {
            if (scope != null && scope.containsKey("_UID")) { return Integer.parseInt(String.valueOf(scope.get("_UID"))); }
            if (scope != null && scope.containsKey("USER")) { int u = getUserID((String) scope.get("USER")); if (u != -1) { return u; } }
        } catch (Exception e) { }
        return 1000;
    }
    // | (/proc virtual filesystem)
    public String[] procFiles() { return new String[] { "cpuinfo", "meminfo", "uptime", "version" }; }
    public Vector procEntries(int uid) {
        Vector out = new Vector();
        for (Enumeration keys = sys.keys(); keys.hasMoreElements();) {
            String pid = (String) keys.nextElement();
            Process p = (Process) sys.get(pid);
            if (p == null) { continue; }
            if (uid == 0 || p.uid == uid) { out.addElement(pid + "/"); }
        }
        return out;
    }
    public Vector procDirEntries(String pidStr, int uid) {
        Vector out = new Vector();
        Process p = (Process) sys.get(pidStr);
        if (p == null || (uid != 0 && p.uid != uid)) { return out; }
        out.addElement("cmdline"); out.addElement("comm"); out.addElement("stat"); out.addElement("status");
        return out;
    }
    public String readProc(String path, int uid) {
        if (path == null || !path.startsWith("/proc/")) { return null; }
        String rest = path.substring(6);
        if (rest.length() == 0) { return null; }
        String[] parts = split(rest, '/');
        if (parts.length == 0) { return null; }

        String top = parts[0];
        if (parts.length == 1) {
            if (top.equals("uptime")) { return "" + ((System.currentTimeMillis() - uptime) / 1000); }
            else if (top.equals("version")) { return "OpenTTY " + build + " (J2ME Lua)"; }
            else if (top.equals("meminfo")) {
                return "MemTotal:      " + (runtime.totalMemory() / 1024) + " kB\nMemFree:       " + (runtime.freeMemory() / 1024) + " kB\nMemAvailable:  " + (runtime.freeMemory() / 1024) + " kB";
            }
            else if (top.equals("cpuinfo")) { return "processor\t: 0\nmodel name\t: J2ME Virtual CPU\nvendor_id\t: OpenTTY\n"; }
            return null;
        }

        String pidStr = top, file = parts[1];
        Process p = (Process) sys.get(pidStr);
        if (p == null) { return null; }
        if (uid != 0 && p.uid != uid) { return null; }

        long s = (System.currentTimeMillis() - p.startTime) / 1000;
        if (file.equals("status")) {
            return "Name:\t" + p.name + "\nState:\tR (running)\nPid:\t" + p.pid + "\nPPid:\t" + (p.pid.equals("1") ? "0" : "1") + "\nUid:\t" + p.uid + "\nGid:\t" + p.uid + "\nUtime:\t" + s + "\nStime:\t0\nPriority:\t" + p.priority + "\nNice:\t" + (p.priority - 10) + "\nThreads:\t1\nOwner:\t" + p.owner;
        }
        else if (file.equals("cmdline")) { return (p.cmd != null && p.cmd.length() > 0 ? p.cmd : p.name) + "\0"; }
        else if (file.equals("comm")) { return p.name != null ? p.name : ""; }
        else if (file.equals("stat")) { return p.pid + " (" + (p.name != null ? p.name : "") + ") R " + (p.pid.equals("1") ? "0" : "1") + " " + p.uid + " " + p.uid + " 0 0 0 0 " + s + " 0 0 " + s + " 0 0 20"; }
        return null;
    }
    // | (Normalize Path)
    public String joinpath(String file, Hashtable scope) {
        String pwd = scope.containsKey("PWD") ? (String) scope.get("PWD") : "/";
    
        if (file.startsWith("/")) { return file; }
        
        String fullPath = pwd + file;

        Vector components = new Vector();
        String[] parts = split(fullPath, '/');
        
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            
            if (part.equals(".")) {
                continue;
            } else if (part.equals("..")) {
                if (components.size() > 0) {
                    if (!components.lastElement().equals("")) {
                        components.removeElementAt(components.size() - 1);
                    }
                }
            } else {
                components.addElement(part);
            }
        }

        if (components.size() == 0) { return "/"; }
        StringBuffer result = new StringBuffer();

        for (int i = 0; i < components.size(); i++) {
            String comp = (String) components.elementAt(i);
            if (i == 0 && comp.equals("")) { result.append("/"); } 
            else if (i > 0 || !comp.equals("")) {
                result.append(comp);
                if (i < components.size() - 1) { result.append("/"); }
            }
        }

        if (fullPath.endsWith("/") && !result.toString().endsWith("/")) {
            result.append("/");
        }
        
        return result.toString();
    }
    public String solvepath(String path, Hashtable scope) { 
        String root = scope.containsKey("ROOT") ? (String) scope.get("ROOT") : "";

        if (path == null) { return "/"; }
        else if (root.equals("/") || path.startsWith("/dev/") || path.startsWith("/mnt/") || path.startsWith("/proc/") || path.startsWith("/tmp/") || path.startsWith("/boot/") || path.equals("/boot")) { return path; }
        else if (path.startsWith("/")) { return root.endsWith("/") ? (root.length() > 1 ? root + path.substring(1) : root) : root + path; } return path;
    }
    public String redirect(String path) {
        if (path == null || path.length() == 0 || chroot == null || chroot.length() == 0) { return path; }
        if (path.equals(chroot) || path.startsWith(chroot + "/")) { return path; }
        if (path.equals("/boot") || path.startsWith("/boot/") || path.equals("/proc") || path.startsWith("/proc/") || path.equals("/tmp") || path.startsWith("/tmp/") || path.equals("/mnt") || path.startsWith("/mnt/") || path.equals("/dev") || path.startsWith("/dev/")) { return path; }
        String base = chroot.endsWith("/") ? chroot : chroot + "/";
        if (path.equals("/")) { return base; }
        return base + path.substring(1);
    }
    // | (Archive Structures)
    public int addFile(String filename, String content, String archive, int index) { return addFile(filename, content.getBytes(), archive, index); }
    public int addFile(String filename, byte[] data, String archive, int index) { return writeRMS("OpenRMS", (delFile(filename, archive) + ("[\1BEGIN:" + filename + "\1]\n" + (isPureText(data) ? new String(data) : "[B64]" + encodeBase64(data)) + "\n[\1END\1]\n")).getBytes(), index); }

    public String delFile(String filename, String content) {
        String startTag = "[\1BEGIN:" + filename + "\1]";
        int start = content.indexOf(startTag);
        if (start == -1) { return content; }
        
        int end = content.indexOf("[\1END\1]", start);
        if (end == -1) { return content; }
        
        end += "[\1END\1]".length();
        
        if (end < content.length() && content.charAt(end) == '\n') { end++; }
        
        return content.substring(0, start) + content.substring(end);
    }
    public byte[] read(String filename, String archive) {
        String startTag = "[\1BEGIN:" + filename + "\1]";
        int start = archive.indexOf(startTag);
        if (start == -1) { return null; }
        
        int headerEnd = archive.indexOf('\n', start);
        if (headerEnd == -1) { return null; }
        headerEnd++; 
        
        int endTag = archive.indexOf("[\1END\1]", headerEnd);
        if (endTag == -1) { return null; }
        
        String content = archive.substring(headerEnd, endTag).trim();
        
        if (content.startsWith("[B64]")) { return decodeBase64(content.substring(5)); } 
        else { return content.getBytes(); }
    }
    // | (Base64)
    public String encodeBase64(byte[] data) {
        String base64Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuffer result = new StringBuffer();
        
        for (int i = 0; i < data.length; i += 3) {
            int b1 = data[i] & 0xFF;
            int b2 = (i + 1 < data.length) ? data[i + 1] & 0xFF : 0;
            int b3 = (i + 2 < data.length) ? data[i + 2] & 0xFF : 0;
            
            int triple = (b1 << 16) | (b2 << 8) | b3;
            
            result.append(base64Chars.charAt((triple >> 18) & 0x3F));
            result.append(base64Chars.charAt((triple >> 12) & 0x3F));
            
            if (i + 1 < data.length) { result.append(base64Chars.charAt((triple >> 6) & 0x3F)); } else { result.append('='); }
            if (i + 2 < data.length) { result.append(base64Chars.charAt(triple & 0x3F)); } else { result.append('='); }
        }
        
        return result.toString();
    }
    public byte[] decodeBase64(String data) {
        String base64Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        
        StringBuffer clean = new StringBuffer();
        for (int i = 0; i < data.length(); i++) {
            char c = data.charAt(i);
            if (c != '\n' && c != '\r' && c != ' ' && c != '\t') {
                clean.append(c);
            }
        }
        data = clean.toString();
        
        if (data.length() % 4 != 0) { return null; }
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        
        for (int i = 0; i < data.length(); i += 4) {
            int[] sextets = new int[4];
            int padding = 0;
            
            for (int j = 0; j < 4; j++) {
                char c = data.charAt(i + j);
                if (c == '=') { 
                    padding++; 
                    sextets[j] = 0; 
                } else { 
                    sextets[j] = base64Chars.indexOf(c); 
                    if (sextets[j] < 0) { 
                        return null; 
                    } 
                }
            }
            
            int triple = (sextets[0] << 18) | (sextets[1] << 12) | (sextets[2] << 6) | sextets[3];
            
            baos.write((triple >> 16) & 0xFF);
            if (padding < 2) { baos.write((triple >> 8) & 0xFF); }
            if (padding < 1) { baos.write(triple & 0xFF); }
        }
        
        return baos.toByteArray();
    }
    // |
    public boolean isPureText(byte[] data) {
        int textCount = 0;
        int sampleSize = Math.min(data.length, 100);
        
        for (int i = 0; i < sampleSize; i++) {
            byte b = data[i];
            if ((b >= 32 && b <= 126) || b == 9 || b == 10 || b == 13) {
                textCount++;
            }
        }
        
        return (textCount * 100) > (sampleSize * 95);
    }    
    // |
    // | -=-=-=-=-=-=-=-=-=-=-
    // Java Virtual Machine
    public int javaClass(String name) { try { Class.forName(name); return 0; } catch (ClassNotFoundException e) { return 3; } } 
    public String getName() { String s; StringBuffer BUFFER = new StringBuffer(); if ((s = System.getProperty("java.vm.name")) != null) { BUFFER.append(s).append(", ").append(System.getProperty("java.vm.vendor")); if ((s = System.getProperty("java.vm.version")) != null) { BUFFER.append('\n').append(s); } if ((s = System.getProperty("java.vm.specification.name")) != null) { BUFFER.append('\n').append(s); } } else if ((s = System.getProperty("com.ibm.oti.configuration")) != null) { BUFFER.append("J9 VM, IBM (").append(s).append(')'); if ((s = System.getProperty("java.fullversion")) != null) { BUFFER.append("\n\n").append(s); } } else if ((s = System.getProperty("com.oracle.jwc.version")) != null) { BUFFER.append("OJWC v").append(s).append(", Oracle"); } else if (javaClass("com.sun.cldchi.jvm.JVM") == 0) { BUFFER.append("CLDC Hotspot Implementation, Sun"); } else if (javaClass("com.sun.midp.Main") == 0) { BUFFER.append("KVM, Sun (MIDP)"); } else if (javaClass("com.sun.cldc.io.ConsoleOutputStream") == 0) { BUFFER.append("KVM, Sun (CLDC)"); } else if (javaClass("com.jblend.util.SortedVector") == 0) { BUFFER.append("JBlend, Aplix"); } else if (javaClass("com.jbed.io.CharConvUTF8") == 0) { BUFFER.append("Jbed, Esmertec/Myriad Group"); } else if (javaClass("MahoTrans.IJavaObject") == 0) { BUFFER.append("MahoTrans"); } else { BUFFER.append("Unknown"); } return BUFFER.append('\n').toString(); }
}
// | 
// Process
class Process {
    private OpenTTY midlet = null;
    private Hashtable elfArgs;
    public String name, owner, pid, parentPid, cmd;
    public Hashtable scope, db = new Hashtable(), net = new Hashtable();
    public final long startTime;
    public int uid = 1000, priority = DEFAULT_PRIORITY, exitStatus = 0;
    public boolean exited = false;

    public static final int MIN_PRIORITY = 0, DEFAULT_PRIORITY = 10, MAX_PRIORITY = 20;
  
    public Object stdout, stderr;
    public Object handler = null, sighandler = null;
    public Displayable screen = null;
    public Lua lua = null;
    public ELF elf = null;

    public Process(OpenTTY midlet, String name, String command, String owner, int uid, String pid, Object stdout, Hashtable scope) { this.lua = new Lua(midlet, uid, pid, this, stdout, scope); this.name = name; this.owner = owner; this.uid = uid; this.pid = pid; this.stdout = stdout; this.stderr = stdout; this.scope = scope; this.startTime = System.currentTimeMillis(); }
    public Process(OpenTTY midlet, String name, String command, String owner, int uid, String pid, Object stdout, Hashtable args, Hashtable scope) { this.midlet = midlet; this.elfArgs = args; this.name = name; this.owner = owner; this.uid = uid; this.pid = pid; this.stdout = stdout; this.stderr = stdout; this.scope = scope; this.startTime = System.currentTimeMillis(); }

    // ELF owns a 1 MB guest memory buffer, so do not allocate it for Lua processes.
    public ELF getELF() { if (elf == null) { elf = new ELF(midlet, elfArgs, stdout, scope, uid, pid, this); } return elf; }

    public String toString() { return "{ name=" + name + ", owner=" + owner + ", uid=" + uid + ", pid=" + pid + ", ppid=" + parentPid + ", " + (lua != null ? "lua=" + lua + ", " : elf != null ? "elf=" + elf + ", " : "") + (handler != null ? "handler=" + handler + ", " : "") + "priority=" + priority + ", scope=" + scope + ", db=" + db + " }"; }
}
// |
// | 10k commits
// Goodbye 2025
// EOF
