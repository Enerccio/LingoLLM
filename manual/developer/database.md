---
label: Database & migrations
order: 950
covers:
  - lingollm/src/main/resources/migration
  - lingollm/src/main/java/com/github/enerccio/lingollm/LingoLLMConfiguration.java
  - lingollm/src/main/java/com/github/enerccio/lingollm/LingoLLMDatabase.java
  - lingollm/src/main/resources/META-INF/spring/datasources-config.xml
  - lingollm/src/main/webapp/config/persistence.xml
  - lingollm/src/main/java/com/github/enerccio/tools
  - lingollm/src/test/java/com/github/enerccio/lingollm/db
---

# Database & migrations

LingoLLM keeps all its data in one SQLite file. The schema is created and upgraded by Flyway migrations, and
Hibernate maps the entities onto it but never changes it. This page explains the setup, the conventions of the schema
and how to write a migration. What the tables contain is described in [Domain model](domain-model.md). The data source,
the checks of a database, encryption, backups and restores are the platform's: see its
[Configuration](https://enerccio.github.io/llm-vaadin-commons/configuration/) page.

## The database file

| | |
|---|---|
| File | `<user.home>/.lingollm/lingollm.sqlite`, with `lingollm.sqlite-wal` and `-shm` while it runs |
| JDBC URL | `jdbc:sqlite:<file>?busy_timeout=10000&journal_mode=WAL` (built by the platform's `Configuration.resolveDb`) |
| Driver | `org.sqlite.JDBC` (`sqlite-jdbc`) |
| Pool | the platform's `ReadWriteRoutingDataSource` (read-only transactions get a connection of their own) |
| Journal | WAL - readers don't block the writer; writers wait up to 10 s (`busy_timeout`) for each other |
| Foreign keys | Not enforced (`PRAGMA foreign_keys` is off), see [Conventions](#schema-conventions) |

The beans are in `src/main/resources/META-INF/spring/datasources-config.xml`:

```mermaid
flowchart LR
    conf["configuration<br/>resolveDb()"] --> ds["dataSource<br/>BasicDataSource"]
    ds --> fw["flyway<br/>init-method=migrate"]
    ds --> proxy["ds<br/>TransactionAwareDataSourceProxy"]
    fw -. "depends-on" .-> emf
    proxy --> emf["emf<br/>EntityManagerFactory (PU)"]
    proxy --> jdbc["jdbcTemplate"]
    emf --> em["em<br/>SharedEntityManagerBean"]
    emf --> tm["transactionManager<br/>JpaTransactionManager 'common'"]
```

- `flyway` migrates the database when the context starts; `emf` depends on it, so Hibernate only sees a migrated
  schema.
- Hibernate and `jdbcTemplate` use the data source through `TransactionAwareDataSourceProxy`, so plain JDBC code
  joins the current JPA transaction.
- The persistence unit `PU` is defined in `src/main/webapp/config/persistence.xml`: the list of entity classes
  (`exclude-unlisted-classes`), the dialect and `hibernate.hbm2ddl.auto=validate`.

### Looking into the database

The file is an ordinary SQLite database. While LingoLLM runs, open it read-only so you don't hold locks:

```sh
sqlite3 -readonly ~/.lingollm/lingollm.sqlite
sqlite> .tables
sqlite> select version, description, success from flyway_schema_history;
sqlite> select id, nameOverride, cast(extendedContent as text) from languages;
```

`extendedContent` columns hold UTF-8 JSON, so `cast(... as text)` (or `json_extract`) shows the
[extended attributes](domain-model.md#extendableentity---extended-attributes). Timestamps (`creation`,
`modification`, `lastOpened`) are stored as milliseconds since the epoch, booleans as `0` / `1`.

## Startup: migrate, then validate

0. **Reinitialization** (`LingoLLMConfiguration`), a development aid: a fresh database of the bundled migrations
   with your test data. See [below](#reinitializing-for-development).
1. The platform's `Configuration.resolveDb` swaps in a staged database restore, if there is one, and saves a copy of
   an existing database that is behind the bundled migrations (`db-backups/pre-migration-*`).
2. Flyway runs every pending migration from `classpath:migration` (`src/main/resources/migration/`) and records it in
   `flyway_schema_history`.
3. Hibernate builds the `EntityManagerFactory` and **validates** the schema against the entities: every mapped table
   and column must exist with a compatible type. It never creates or alters anything.

If either step fails, the Spring context doesn't start and LingoLLM doesn't serve any page; the cause is in the
log. Typical messages:

| Message | Cause |
|---|---|
| `Schema-validation: missing column [x] in table [y]` | An entity field was mapped as a column without a migration. |
| `Schema-validation: missing table [x]` | A new entity without a migration, or the migration names the table differently. |
| `Validate failed: Migrations have failed validation ... checksum mismatch` | An already applied migration file was edited (before 1.0.0: delete the development database, or reinitialize). |
| `Migration V<n>__... failed` | The SQL of a migration failed; startup stops. |

`LingoLLMDatabase.SCHEMA` (`DatabaseCheck.Schema`) tells the platform where the migrations are and which tables a
database must have to be accepted (on a restore or an upload): the platform's core tables and `languages`.

### Reinitializing for development

Start with `-Dreinitialize-with-sql=/path/to/file.sql` (the desktop launcher: `--reinitialize-with-sql <file>`) to get
a fresh database of the bundled migrations with your test data:

- `LingoLLMConfiguration.afterPropertiesSet` reads the script into memory, then wipes the content of the application
  folder (`~/.lingollm`) before the platform creates anything in it. The folder itself, `secret.key` (so encrypted
  values in the script stay readable), the installed extensions (`extensions/`, so the AIs of the script keep their
  providers) and the launcher's `desktop/` subfolder stay. Nothing is deleted when the script
  is not a readable file or the folder is a filesystem root or the home folder.
- `resolveDb` has Flyway create and migrate the database (the Flyway bean has nothing left to do) and runs the script
  on it in one transaction. Lines with only `BEGIN`, `COMMIT` or `END` are dropped first, so a `sqlite3 .dump` can be
  used; statements end with `;` (Spring `ScriptUtils`), so a trigger body with `;` inside does not work. A script that
  fails is rolled back and stops the startup.
- **The argument wipes the data at every start it is present for**, so remove it after the start.

## Migrations

| Version | File | Change |
|---|---|---|
| V1 | `V1__initial.sql` | The initial schema: first the platform's tables (its `V1__platform.sql` and the later platform migrations: `users`, `permissions`, `settings`, `ais`, `usages`, `resources`, ...), then LingoLLM's: `languages`, `free_chats`, `free_chat_messages`, the tables of the tests, `glyphs`, `words`, `decks`, `deck_cards`, `grammar_points`, `daily_statistics`, `lessons`, `review_records` and `stories`, each with its `<table>_SEQ` id table and the indexes of the lookups. |
| V2 | `V2__translations.sql` | `translations` (the exercises of the Translations tab: `topic`, `level`; the sentences and answers are extended attributes), its `translations_SEQ` and the index by user, profile and deletion. |
| V3 | `V3__webhooks.sql` | `webhooks` and `webhook_deliveries` (the platform's webhooks, copied from its test schema `V6__webhooks.sql`: a user's addresses and the events kept and retried; see [Webhooks](webhooks.md)), their `_SEQ` tables and indexes. |
| V4 | `V4__topics.sql` | `complex_topics` (the topics of the Topics tab: `finished`; the plan, the learner's step, the error and the day of the overnight preparation are extended attributes), its `complex_topics_SEQ` and the index by user, profile and deletion; `lessons.topic_id` (the topic a lesson of the kind `TOPIC` belongs to) and its index. |

The platform ships no migrations of its own to the application: its schema is copied into LingoLLM's `V1`. When the
platform adds a migration, copy its SQL into a new `V<n>` file of LingoLLM.

`V1__initial.sql` is frozen: it is applied to deployed databases, so every change of the model is a new `V<n>` file,
see the rules below. (After removing or renaming a script, `rm -rf lingollm/target/classes/migration`: stale scripts
stay in `target/classes`.)

### Rules

- **Never change a migration that has been released.** Flyway stores a checksum of each applied file and refuses to
  start when it changes. Fix mistakes with a new migration.
- **Name** files `V<next number>__<what_it_does>.sql` (two underscores). Versions are plain integers here.
- **One migration per change**, together with the entity change in the same commit.
- **Keep data.** Users upgrade in place - every migration must turn any existing database into the new schema
  without losing data. Convert old values in SQL.
- **Only SQL that SQLite understands.** See [SQLite limitations](#sqlite-limitations).
- **Prefer extended attributes.** A field stored in `extendedContent` needs no migration at all; add a column only
  when the value is used in queries (see [Domain model](domain-model.md#adding-a-field-or-an-entity)).

### Adding a column

```sql
-- V2__language_archived.sql
ALTER TABLE languages
    ADD COLUMN archived boolean not null default false;
```

`ADD COLUMN` with `not null` needs a `default`, otherwise existing rows can't get a value. Then map it in the entity:

```java
@Column(nullable = false)
private boolean archived = false;
```

### Adding a table

A new entity needs its table, its sequence table with a first row, and its indexes. Hibernate uses
`GenerationType.AUTO`, which on SQLite means a table-backed sequence named `<table>_SEQ` with a pooled optimizer
(ids are reserved in blocks of 50 - gaps in ids are normal):

```sql
-- V2__notebooks.sql
create table notebooks
(
    id              bigint      not null primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    language_id     bigint
);

create index ix_notebooks_user on notebooks (userId, is_deleted);
create index ix_notebooks_language on notebooks (language_id);

create table notebooks_SEQ
(
    next_val bigint
);

INSERT INTO notebooks_SEQ (next_val) VALUES (1);
```

The columns of `BaseEntity` / `OwnedEntity` / `ExtendableEntity` are always the same: `id`, `creation`,
`is_deleted`, `modification`, `uuid`, `userId` (owner), `extendedContent` and `_fulltext`. Then list the class in
`persistence.xml`. For joined inheritance (a subtype of `AI`), the subtype table has only `id` plus its
own columns.

### Changing or removing a column

SQLite can rename a column (`ALTER TABLE ... RENAME COLUMN`) and, since 3.35, drop a simple one
(`ALTER TABLE ... DROP COLUMN`), but it can't change a column's type, nullability, default or constraints. For those,
rebuild the table:

```sql
CREATE TABLE languages_new ( ... new definition ... );

INSERT INTO languages_new (id, ...)
SELECT id, ... FROM languages;          -- convert values here

DROP TABLE languages;

ALTER TABLE languages_new RENAME TO languages;

CREATE INDEX ix_languages_user ON languages (userId, is_deleted);   -- indexes are dropped with the old table
```

Recreate every index of the old table. Removing an entity field without removing the column is harmless - validation
only checks that mapped columns exist.

### Generating the SQL

`com.github.enerccio.tools.GenerateFlywayDiff` (in `src/main/java/com/github/enerccio/tools/`) asks Hibernate what it
would change to make an existing database match the entities, and prints the SQL. Run its `main` from the
repository root (it reads `lingollm/src/main/webapp/config/persistence.xml`), with `-Duser.home` pointing to a
development home whose database is at the current schema version. Treat the output as a draft:

- Hibernate only creates and adds; it never drops or changes columns.
- It doesn't know about data conversion, defaults for existing rows or the table rebuilds SQLite needs.
- It may print Hibernate's temporary tables (`HT_*`, `HTE_*`, see below) - leave them out.

### Testing a migration

Every test that boots the Spring context (`LingoLLMTestBase`) migrates a fresh database with the real Flyway
configuration and validates it against `persistence.xml`, so a wrong script or an entity without a column fails nearly
every test. `db/DatabaseRestoreCheckTest` and `db/PreMigrationBackupTest` cover the checks around restores and the copy
saved before an upgrade. When you add a second migration, add a test that builds a database at the previous version (a
`Flyway` with `setTarget`, see `PreMigrationBackupTest.databaseAt`), inserts data and migrates it, so the data
conversion is checked; the tests that need two versions (an older database being copied before an upgrade, a restore
whose migration fails) were dropped from the port because there was only `V1` to build them from.

## Schema conventions

**Names.** Tables are plural (`languages`, `free_chats`, `free_chat_messages`), set by `@Table(name = ...)`. Columns use the Java
field name (`nameOverride`, `maxContext`); relations end in `_id` (`language_id`, `parentChat_id`), except the owner,
which is `userId`, and the soft delete flag, `is_deleted`. Indexes exist only in the migrations, see
[Indexes](#indexes).

**No foreign key constraints.** The tables have no `REFERENCES` clauses (SQLite wouldn't enforce them: `PRAGMA foreign_keys` is off). Integrity is kept by the application: rows are soft
deleted, so references stay valid, and the admin *Cleanup* follows the
[cleanup references](https://enerccio.github.io/llm-vaadin-commons/entities-and-services/#cleanup-references) to decide what may be purged. Code that hard deletes must
clear or move references itself (see `ChatTrashPolicy.beforePermanentDelete`, which moves the replies of a message
that is deleted for good to its parent). Because cleanup nulls references
before it purges, a column that holds one must be nullable in the table (`free_chat_messages.parentChat_id`, `usages.ai_id`).

**Enums.** Stored by name, except a few of the platform's.
The platform's `SaneSQLiteDialect` turns off the `CHECK` constraints that Hibernate would otherwise generate for enum columns, so a
new enum value doesn't need a table rebuild.

**Large values.** Text that can be long (`name`, `uri`, `apiKey`...) is `@Lob` → `clob`; `extendedContent` is a
`blob` with JSON. SQLite doesn't enforce lengths, so `varchar(255)` is only documentation.

**Encrypted columns.** Secrets are stored encrypted, see [Encrypted columns](#encrypted-columns).

**Hibernate's temporary tables.** The `HT_*` / `HTE_*` tables Hibernate uses for bulk HQL statements on entities with
joined inheritance are not in `V1`: Hibernate creates them itself when it needs them.

## Indexes

Indexes are created only by Flyway migrations; the entities don't declare any (`@Table(indexes = ...)`), because
Hibernate only validates the schema and never creates them. Name them `ix_<table>_<what>`.

Index what the queries filter on, in the order of the `WHERE` clause, with the equality columns first and the
`ORDER BY` column last:

| Index | Used by |
|---|---|
| `<table> (userId, is_deleted)` | Listing and finding the owner's entities (`ais`, `languages`). |
| `free_chats (userId, language_id, is_deleted)` | The chats of a language profile. |
| `glyphs (userId, language_id, script, is_deleted, name)` | The stored glyphs of a script in a profile, by name (`GlyphService.withStored`, `burned`). |
| `words (userId, language_id, is_deleted, name)` | The stored words of a profile, by name (`WordService.withStored`, `findByNames`). |
| `daily_statistics (userId, language_id, is_deleted, day)` | The days of a profile (`StatisticsService`). |
| `lessons (userId, language_id, is_deleted, day)` | The lessons of a profile, today's (`LessonService`). |
| `lessons (topic_id)` | The lessons of a topic (`ComplexTopicService.findLessons`). |
| `complex_topics (userId, language_id, is_deleted)` | The topics of a profile (`ComplexTopicService`). |
| `review_records (userId, language_id, is_deleted, itemType, itemId)` | The history of an item, the answers per item (`ReviewRecordService.findForItem`, `countByItem`). |
| `review_records (userId, language_id, is_deleted, reviewed)` | The answers of a period (`ReviewRecordService.count`). |
| `stories (userId, language_id, is_deleted)` | The stories of a profile (`StoryService`). |
| `grammar_points (userId, language_id, is_deleted, name)` | The grammar points of a profile, by pattern (`GrammarService.findByName`). |
| `glyphs`, `words`, `grammar_points (userId, language_id, is_deleted, nextReview)` | The items due for a review (`SrsService.findDue`). |
| `glyphs`, `words (userId, language_id, is_deleted, reverseNextReview)` | The items due for a review reading → writing (`findDue` with `REVERSE`). |
| `decks (userId, language_id, is_deleted)` | The decks of a profile. |
| `deck_cards (parentDeck_id, ordinal)`, `deck_cards (userId, language_id, is_deleted)` | The cards of a deck in order; the counts of the decks of a profile. |
| `free_chat_messages (parentChat_id, creation)`, `free_chat_messages (parent_id)` | Messages of a chat in order, children of a message. |
| `ais (shared, is_deleted)` | The shared AIs every user sees next to their own. |
| `usages (ai_id, userId)` (unique), `usages (userId, is_deleted)` | The usage of an AI by a user (the row `UsageRepository.add` updates), the usages of a user. |
| `resources (userId, hash)` | Deduplication of uploaded files. |
| `resources (userId, is_deleted, creation)` | The Resources tab: the user's files, newest first. |
| `resources (clazz, objectId)` | Resources used by an object (the loose link). |
| `settings (key, userId)` | Loading a settings object. |

A single-column index on `is_deleted` alone helps only the *Cleanup* (few rows are deleted); don't add new ones.
Check a query with `EXPLAIN QUERY PLAN` in SQLite - `SCAN <table>` means a full table scan, `SEARCH ... USING INDEX`
means the index is used.

## Encrypted columns

API keys are stored encrypted with the key in `<data folder>/secret.key` (the platform's `EncryptedStringConverter`,
see its [Configuration](https://enerccio.github.io/llm-vaadin-commons/configuration/) page). Use the same converter
for any new secret column.

## SQLite limitations

| Limitation | Consequence |
|---|---|
| One writer at a time | Writes are serialized; long transactions block other users' writes (up to `busy_timeout`, then `SQLITE_BUSY`). Keep transactions short and never call a model inside one - such code runs outside transactions (`@NoTx`). |
| `ALTER TABLE` is limited | Type, nullability and constraint changes need a table rebuild. |
| DDL in transactions | SQLite supports transactional DDL, so a failing migration is rolled back completely. |
| No `VACUUM` inside a transaction | `VACUUM INTO` for backups runs with `@NoTx`. |
| Dynamic typing | A column accepts any value; the entity mapping is what keeps types consistent. |

## Database backups and restores

Backups (`VACUUM INTO` copies in `db-backups/`, manual and scheduled) and restores (staged as
`lingollm.sqlite.restore`, checked and applied on the next start) are the platform's `DatabaseBackupService` and
`Configuration`. The check of a backup uses `LingoLLMDatabase.SCHEMA`: a database without `languages` is another
application's and is refused. API keys in a backup are encrypted with the installation's `secret.key`; a backup
restored on another installation loses them unless `secret.key` is copied along.

## Tests and the database

Tests don't touch your data: `LingoLLMTestBase` starts the Spring configuration with the data folder in
`target/test-home/ctx-*`, so every test context gets a fresh database migrated by the real Flyway configuration. See
[Testing](testing.md).
