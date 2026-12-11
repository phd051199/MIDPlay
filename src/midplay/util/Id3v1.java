package midplay.util;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;

/** Minimal MP3 ID3v1/v1.1 tag reader/writer for local files. */
public final class Id3v1 {
  public static final class Tag {
    public String title = "";
    public String artist = "";
    public String album = "";
    public String year = "";
    public String comment = "";
    public int genre = 255; // 255 = unknown
    public boolean hasTag;

    public String safeTitle(String fallback) {
      return title != null && title.length() > 0 ? title : (fallback == null ? "" : fallback);
    }
    public String safeArtist(String fallback) {
      return artist != null && artist.length() > 0 ? artist : (fallback == null ? "" : fallback);
    }
  }

  private Id3v1() {}

  public static Tag read(String path) {
    Tag tag = new Tag();
    if (path == null || !path.toLowerCase().endsWith(".mp3")) {
      return tag;
    }
    FileConnection fc = null;
    InputStream in = null;
    try {
      fc = (FileConnection) Connector.open(path, Connector.READ);
      if (!fc.exists()) {
        return tag;
      }
      long size = fc.fileSize();
      if (size < 128) {
        return tag;
      }
      in = fc.openInputStream();
      skipFully(in, size - 128);
      byte[] buf = new byte[128];
      readFully(in, buf, 0, 128);
      if (buf[0] != 'T' || buf[1] != 'A' || buf[2] != 'G') {
        return tag;
      }
      tag.hasTag = true;
      tag.title = readField(buf, 3, 30);
      tag.artist = readField(buf, 33, 30);
      tag.album = readField(buf, 63, 30);
      tag.year = readField(buf, 93, 4);
      tag.comment = readField(buf, 97, 30);
      tag.genre = buf[127] & 0xFF;
    } catch (Throwable t) {
      // ignore; return what we have
    } finally {
      Utils.closeQuietly(in);
      close(fc);
    }
    return tag;
  }

  public static void write(String path, Tag tag) throws IOException {
    if (path == null || !path.toLowerCase().endsWith(".mp3")) {
      throw new IOException("Not an MP3 file");
    }
    if (tag == null) tag = new Tag();
    FileConnection fc = null;
    try {
      fc = (FileConnection) Connector.open(path, Connector.READ_WRITE);
      if (!fc.exists()) {
        throw new IOException("File not found");
      }
      long size = fc.fileSize();
      boolean hasExisting = false;
      if (size >= 128) {
        InputStream in = null;
        try {
          in = fc.openInputStream();
          skipFully(in, size - 3);
          byte[] head = new byte[3];
          readFully(in, head, 0, 3);
          hasExisting = head[0] == 'T' && head[1] == 'A' && head[2] == 'G';
        } finally {
          Utils.closeQuietly(in);
        }
      }
      byte[] block = new byte[128];
      block[0] = (byte) 'T';
      block[1] = (byte) 'A';
      block[2] = (byte) 'G';
      writeField(block, 3, 30, tag.title);
      writeField(block, 33, 30, tag.artist);
      writeField(block, 63, 30, tag.album);
      writeField(block, 93, 4, tag.year);
      writeField(block, 97, 30, tag.comment);
      block[127] = (byte) (tag.genre & 0xFF);
      long writePos = hasExisting ? (size - 128) : size;
      OutputStream out = null;
      try {
        out = fc.openOutputStream(writePos);
        out.write(block);
        out.flush();
      } finally {
        Utils.closeQuietly(out);
      }
    } finally {
      close(fc);
    }
  }

  private static void writeField(byte[] buf, int off, int len, String value) {
    for (int i = 0; i < len; i++) buf[off + i] = 0;
    if (value == null) return;
    byte[] bytes;
    try {
      bytes = value.getBytes("ISO-8859-1");
    } catch (Exception e) {
      bytes = value.getBytes();
    }
    int n = bytes.length;
    if (n > len) n = len;
    for (int i = 0; i < n; i++) {
      int b = bytes[i] & 0xFF;
      buf[off + i] = (byte) (b == 0 ? 32 : b);
    }
  }

  private static String readField(byte[] buf, int off, int len) {
    int end = off + len;
    // trim trailing nulls/spaces
    while (end > off) {
      int b = buf[end - 1] & 0xFF;
      if (b == 0 || b == 32) end--; else break;
    }
    if (end <= off) return "";
    try {
      return new String(buf, off, end - off, "ISO-8859-1").trim();
    } catch (Exception e) {
      return new String(buf, off, end - off).trim();
    }
  }

  private static void readFully(InputStream in, byte[] buf, int off, int len) throws IOException {
    int total = 0;
    while (total < len) {
      int n = in.read(buf, off + total, len - total);
      if (n < 0) throw new IOException("EOF");
      total += n;
    }
  }

  private static void skipFully(InputStream in, long n) throws IOException {
    long left = n;
    while (left > 0) {
      long skipped = in.skip(left);
      if (skipped <= 0) {
        if (in.read() < 0) throw new IOException("EOF");
        skipped = 1;
      }
      left -= skipped;
    }
  }

  private static void close(FileConnection fc) {
    if (fc != null) {
      try { fc.close(); } catch (Exception e) {}
    }
  }
}
