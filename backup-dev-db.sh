DB=~/.lingollm/lingollm.sqlite
# the rows of every table; a sequence (X_SEQ, Hibernate's table generator) is written as one row that replaces the one
# V1 inserts, above the highest id of its table, so a database loaded from the dump does not hand out used ids
{
for t in $(sqlite3 "$DB" "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name <> 'flyway_schema_history' AND name NOT LIKE '%\_SEQ' ESCAPE '\'"); do
  sqlite3 "$DB" ".headers on" ".mode insert $t" "SELECT * FROM $t;"
done
for s in $(sqlite3 "$DB" "SELECT name FROM sqlite_master WHERE type='table' AND name LIKE '%\_SEQ' ESCAPE '\'"); do
  t=${s%_SEQ}
  next=$(sqlite3 "$DB" "SELECT max(coalesce((SELECT max(next_val) FROM $s), 1), coalesce((SELECT max(id) + 1 FROM $t), 1))" 2>/dev/null \
    || sqlite3 "$DB" "SELECT coalesce(max(next_val), 1) FROM $s")
  echo "DELETE FROM $s;"
  echo "INSERT INTO $s(next_val) VALUES($next);"
done
} > dev.sql
