"""Exercise the production SQL against SQLite, including existing second-based rows."""

from pathlib import Path
import re
import sqlite3


sql = (
    Path(__file__).resolve().parents[1]
    / "shared/src/commonMain/sqldelight/com/liar/jmcomicplus/data/local/db/AppDatabase.sq"
).read_text(encoding="utf-8")


def ddl(table):
    return re.search(rf"^CREATE TABLE {table} \(.*?\n\);", sql, re.M | re.S)[0]


def statement(name):
    return re.search(rf"^{name}:\s*([^;]+);", sql, re.M)[1]


with sqlite3.connect(":memory:") as db:
    db.execute(ddl("chapter_reads"))
    db.execute(ddl("local_watch_history"))
    save_read = statement("upsertChapterRead")
    latest = statement("selectLatestChapterRead")
    old, now = 1_680_000_000, 1_780_000_000
    db.execute(save_read, (-600_000_019, -600_000_022, 6, old))
    assert db.execute(latest, (-600_000_019,)).fetchone() == (-600_000_019, -600_000_022, 6, old)

    db.execute(save_read, (-600_000_019, -600_000_020, 7, now))
    db.execute(save_read, (-600_000_019, -600_000_018, 8, now))
    assert db.execute(latest, (-600_000_019,)).fetchone() == (-600_000_019, -600_000_018, 8, now)
    db.execute(save_read, (-600_000_019, -600_000_020, 9, now))
    db.execute(save_read, (-700_000_019, -700_000_020, 1, now))
    assert db.execute(latest, (-600_000_019,)).fetchone() == (-600_000_019, -600_000_020, 9, now)

    save_watch = statement("upsertWatchHistory")
    history = statement("selectWatchHistoryByProfile")
    for profile, comic, ts in [
        ("guest", 43, old), ("guest", 41, now), ("guest", 42, now),
        ("guest", 41, now), ("different-profile", 81, now),
    ]:
        db.execute(save_watch, (profile, comic, "fixture", "[]", "", ts))
    assert [(row[0], row[4]) for row in db.execute(history, ("guest", 100))] == [(41, now), (42, now), (43, old)]
    assert [row[0] for row in db.execute(history, ("different-profile", 100))] == [81]

    db.execute(save_watch, ("guest", 81, "Guest title", '["Author"]', "fixture/cover.jpg", now))
    metadata = statement("selectWatchHistoryMetadataByComic")
    assert db.execute(metadata, ("guest", 81)).fetchone() == ("Guest title", '["Author"]', "fixture/cover.jpg")
    assert db.execute(metadata, ("different-profile", 81)).fetchone() == ("fixture", "[]", "")

print("HistoryOrderingCheck passed")
