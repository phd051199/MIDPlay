package midplay.net;

import java.io.OutputStream;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;
import midplay.store.SettingsManager;
import midplay.util.Utils;

public final class BlueskyImageDownloadOperation extends NetworkOperation {
  public interface Listener { void onDownloaded(String path); void onError(Exception e); }
  private final String sourceUrl;
  private final String fileName;
  private final Listener listener;
  public BlueskyImageDownloadOperation(String sourceUrl, String fileName, Listener listener) {
    this.sourceUrl = sourceUrl == null ? "" : sourceUrl;
    this.fileName = fileName == null ? "" : fileName;
    this.listener = listener;
  }
  protected void execute() {
    if (sourceUrl.length() == 0) { listener.onError(new Exception("invalid image")); return; }
    Network connection = new Network(); network = connection; byte[] data;
    try { data = connection.sendHttpGetBytes(sourceUrl); } catch (Exception e) { if (!isStopped()) listener.onError(e); return; }
    if (isStopped()) return;
    if (data == null || data.length == 0) { listener.onError(new Exception("empty image")); return; }
    try {
      String path = write(data);
      if (!isStopped()) listener.onDownloaded(path);
    } catch (Exception e) { if (!isStopped()) listener.onError(e); }
  }

  protected void handleError(Exception e) { listener.onError(e); }

  private String write(byte[] data) throws Exception {
    String base = SettingsManager.getInstance().getBlueskyPath();
    if (base == null || base.length() == 0) base = midplay.store.Configuration.DEFAULT_BLUESKY_PATH;
    if (!base.endsWith("/")) base = base + "/";
    ensureDirectories(base);
    String path = base + sanitize(fileName);
    FileConnection file = null; OutputStream output = null;
    try {
      file = (FileConnection) Connector.open(path, Connector.READ_WRITE);
      if (!file.exists()) file.create(); else file.truncate(0);
      output = file.openOutputStream();
      output.write(data, 0, data.length);
      return path;
    } finally {
      Utils.closeQuietly(output);
      if (file != null) { try { file.close(); } catch (Exception e) {} }
    }
  }

  private void ensureDirectories(String base) throws Exception {
    if (base == null || !base.startsWith("file:///")) return;
    int slash = base.indexOf('/', "file:///".length());
    if (slash < 0) return;
    String current = base.substring(0, slash + 1);
    int next = base.indexOf('/', slash + 1);
    while (next >= 0) {
      current = base.substring(0, next + 1);
      FileConnection dir = null;
      try {
        dir = (FileConnection) Connector.open(current, Connector.READ_WRITE);
        if (!dir.exists()) dir.mkdir();
      } finally {
        if (dir != null) { try { dir.close(); } catch (Exception e) {} }
      }
      next = base.indexOf('/', next + 1);
    }
  }
  private String sanitize(String n) {
    if (n == null) return "image.jpg";
    String s = n.trim(); if (s.length()==0) return "image.jpg";
    StringBuffer b = new StringBuffer();
    for (int i=0;i<s.length();i++) { char c=s.charAt(i); if ((c>='a'&&c<='z')||(c>='A'&&c<='Z')||(c>='0'&&c<='9')||c=='.'||c=='-'||c=='_') b.append(c); }
    String r = b.toString(); if (r.length()==0) r = "image.jpg";
    if (r.indexOf('.') < 0) r = r + ".jpg";
    return r;
  }
}
