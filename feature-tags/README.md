# :feature-tags

The tag editor (tags and cover, with MusicBrainz and the Cover Art Archive) as a Sonora v3 feature module.

- `installTags(...)` is called by a platform shell that ships ffmpeg. The shell builds the `TagEditor` with its own file access (`LocalMediaFiles`) and scanner. The install function:
  - installs `TagEditorFeature` (from `:core-spi`);
  - registers "Edit tags" as a `TrackActionSlot`, shown for a track whose source offers `TagEditableCapability`;
  - registers the editor's dialog as an `OverlaySlot`.
- `TagEditorFeature.edit(target)` opens the editor on any `TagTarget`. The target comes from the track's source. The same contract gives the lyrics feature a file's embedded and `.lrc` lyrics.
- `installTagReader(features)` installs `AudioTagReader`, the `FileTagReader` (from `:core-spi`) that reads network-folder files through ranged reads. Every shell calls it before building the graph, since it needs no ffmpeg. Package `reader` keeps one file per format: `Id3Tags` (ID3v2 and MPEG duration), `FlacOggTags`, `Mp4Tags`, plus `TagBytes` and `TagFields`.
- The editor searches online for one thing at a time, and nothing is written before Save:
  - "Search details online" (`DetailsSearch`) lists MusicBrainz's songs, then compares the picked one field by field; it never touches the cover.
  - "Search cover" (`CoverSearch`) lists the release groups the Cover Art Archive has a front of, by the album, else by the song; it never touches the details. Modelled on Rufin's artwork search.
  - `OnlineSearch` is the state and page both share: the first search uses the song's fields, a reworded one the typed words.
- `MetadataLookup` (MusicBrainz) also gives scrobbling its artist ids.
- Isolation: besides `:core-model`, `:core-spi` and `:core-design`, it depends only on base libraries (`:settings`, `:kmpFfmpeg`, `:download`'s ffmpeg runner, `:media-store`, `:media-scanner`). It never depends on `:commonUi` or a `:source-*` module.
- Strings live in this module's compose-resources. The labels shared with `:commonUi` screens are copied: the tag names, "Edit tags", Cancel and Save.
- Error codes E94001–E94009 keep their sites here (`TagEditor`, `TagEditorDialog`).
