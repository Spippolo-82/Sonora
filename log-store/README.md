# :log-store

The app log: every line from every layer in one SQLite table (`logs.db`), written by `DbLogger`
(a `kmpcommon.log` sink) through `LogStore`.

- **Writing** — `enqueue` timestamps on the caller and never blocks (QuickJS-engine-thread safe); a bounded
  queue drops the oldest line under a burst. One coroutine on `Dispatchers.IO.limitedParallelism(1)` does all
  database work: queued lines are inserted one by one, and every query runs after the lines queued before it.
- **Rows** — `seq` (order across launches), `ts` (epoch ms), `level`, `launch` (32-hex id of the app open,
  `LogStore.launch`), `trail` (the logger's crumb path), `message`
  (stack trace appended for an error). `setMaxLines(n)` caps it: once the table is 10% over `n`, the oldest
  go down to `n`. The shells set it from remote config `telemetry.logLines` (default 5 000)
  after the config has loaded; until then nothing is trimmed.
- **Level** — `setMinLevel(level)` leaves out the lines below it from then on; the user's choice, applied by
  `:commonUi`'s `bindLogLevel`. Until then everything is recorded.
- **Error events** — `claimUnsent(launch, limit)` marks the unsent lines among that launch's
  newest `limit` pending, in one transaction, so a line is never sent twice and a claim never reaches back
  past lines an earlier one took; `pending(limit, afterSeq)` pages
  through claimed lines of every launch until `markSent` settles them. Nothing in Sonora sends them.
- **Feedback** — `exportGzip(fs, path)` dumps every line as text (local time, level, trail, message; a
  `--- launch <id> ---` header per app open) into a gzip file the Feedback report attaches.
- **Reading** — `counts()` (lines, warnings, errors, the oldest line's time) and `page(beforeSeq, limit, level,
  launch, text)`, newest first, for the app's log page; the text is matched in message and trail, and a line is
  redacted again on the way out as in the export.
- **Drivers** — `androidLogDatabaseDriver(context)`, `jvmLogDatabaseDriver(path)`, `nativeLogDatabaseDriver()`.
