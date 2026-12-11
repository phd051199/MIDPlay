package midplay.ui.screen;

import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextField;
import midplay.store.DownloadManager;
import midplay.ui.BaseForm;
import midplay.ui.Commands;
import midplay.ui.Navigator;
import midplay.util.Id3v1;
import midplay.util.Lang;

public final class TagEditorScreen extends BaseForm {
  private final String path;
  private final Runnable onSaved;
  private final TextField titleField;
  private final TextField artistField;
  private final TextField albumField;
  private final TextField yearField;
  private boolean loaded;

  public TagEditorScreen(Navigator navigator, String path, String defaultTitle, String defaultArtist, Runnable onSaved) {
    super(Lang.tr("tags.edit"), navigator);
    this.path = path;
    this.onSaved = onSaved;
    titleField = new TextField(Lang.tr("details.name"), defaultTitle == null ? "" : defaultTitle, 64, TextField.ANY);
    artistField = new TextField(Lang.tr("details.artist"), defaultArtist == null ? "" : defaultArtist, 64, TextField.ANY);
    albumField = new TextField(Lang.tr("tags.album"), "", 64, TextField.ANY);
    yearField = new TextField(Lang.tr("tags.year"), "", 4, TextField.NUMERIC);
    append(titleField);
    append(artistField);
    append(albumField);
    append(yearField);
    addCommand(Commands.formSave());
    load();
  }

  private void load() {
    new Thread(new Runnable() {
      public void run() {
        try {
          final Id3v1.Tag tag = Id3v1.read(path);
          navigator.callSerially(new Runnable() {
            public void run() {
              if (tag != null) {
                if (tag.title.length() > 0) titleField.setString(tag.title);
                if (tag.artist.length() > 0) artistField.setString(tag.artist);
                albumField.setString(tag.album);
                yearField.setString(tag.year);
              }
              loaded = true;
            }
          });
        } catch (Throwable t) {
          loaded = true;
        }
      }
    }).start();
  }

  protected void handleCommand(Command c, Displayable d) {
    if (c == Commands.formSave()) {
      save();
    }
  }

  private void save() {
    final String title = titleField.getString() == null ? "" : titleField.getString().trim();
    final String artist = artistField.getString() == null ? "" : artistField.getString().trim();
    final String album = albumField.getString() == null ? "" : albumField.getString().trim();
    final String year = yearField.getString() == null ? "" : yearField.getString().trim();
    try {
      Id3v1.Tag tag = new Id3v1.Tag();
      tag.title = title;
      tag.artist = artist;
      tag.album = album;
      tag.year = year;
      Id3v1.write(path, tag);
      // update download index metadata if this file is a managed download
      try {
        DownloadManager.getInstance().updateMetadataByPath(path, title, artist);
      } catch (Throwable t) {
      }
      navigator.showAlert(Lang.tr("tags.saved"), AlertType.CONFIRMATION);
      if (onSaved != null) {
        try { onSaved.run(); } catch (Throwable t) {}
      }
      navigator.back();
    } catch (Exception e) {
      navigator.showAlert(Lang.tr("tags.save_failed") + ": " + e.toString(), AlertType.ERROR);
    }
  }
}
