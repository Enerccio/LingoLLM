-- LingoLLM's schema. The platform's tables (llm-vaadin-commons, platform-test-migration V1-V3) come first, LingoLLM's own
-- after them. Until the first release this file is edited instead of adding migrations.

-- === the platform ===

CREATE TABLE users
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    fullName     clob,
    isAdmin      boolean     not null,
    login        varchar(64)
        unique,
    passwordHash clob,
    savedLogins  clob
, failedLogins int NOT NULL DEFAULT 0, lockedUntil bigint NOT NULL DEFAULT 0);

CREATE TABLE resources
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    hash         clob,
    mimeType     varchar(255),
    originalName clob,
    path         varchar(255),
    size         bigint      not null,
    userId       bigint
, objectId BIGINT, clazz VARCHAR(255));

CREATE TABLE settings
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    DTYPE           varchar(255),
    key             varchar(64),
    userId          bigint
, _fulltext clob);

CREATE TABLE ais
(
    id                  bigint      not null
        primary key,
    creation            timestamp,
    is_deleted          boolean     not null,
    modification        timestamp,
    uuid                varchar(36) not null
        unique,
    extendedContent     blob,
    ai_type             tinyint,
    enabledReasoning    boolean,
    jailbreak           clob,
    maxCompletionTokens integer,
    maxContext          integer,
    name                clob,
    needsJailbreak      boolean,
    reasoningEffort     varchar(255),
    userId              bigint
, _fulltext clob, shared boolean not null default false);

CREATE TABLE ais_openaicompat
(
    apiKey    clob,
    model     clob,
    modelName clob,
    uri       clob,
    id        bigint not null
        primary key
);

CREATE TABLE ais_extension
(
    extensionId varchar(255) not null,
    id          bigint       not null
        primary key
);

CREATE TABLE "protocols"
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    maxTokens       integer,
    name            clob,
    protocolType    tinyint,
    replyTokens     integer,
    userId          bigint
, _fulltext clob, shared boolean not null default false);

CREATE TABLE protocols_chatcompletion
(
    id bigint not null
        primary key
);

CREATE TABLE tags
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    value           varchar(255),
    userId          bigint
, _fulltext clob);

CREATE TABLE t2e
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    clazz           varchar(255),
    negative        boolean,
    objectId        bigint,
    userId          bigint,
    tag_id          bigint
, _fulltext clob);

CREATE TABLE "usages"
(
    id                    bigint      not null primary key,
    creation              timestamp,
    is_deleted            boolean     not null,
    modification          timestamp,
    uuid                  varchar(36) not null unique,
    userId                bigint,
    ai_id                 bigint,
    prefillTokens         bigint      not null default 0,
    generatedTokens       bigint      not null default 0,
    requests              bigint      not null default 0,
    lastUsed              timestamp,
    periodPrefillTokens   bigint      not null default 0,
    periodGeneratedTokens bigint      not null default 0
);

CREATE TABLE jobs
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    userId       bigint,
    ownerLogin   varchar(255),
    kind         varchar(64)  not null,
    label        varchar(255),
    status       varchar(16)  not null,
    startedAt    timestamp    not null,
    endedAt      timestamp,
    callCount    integer      not null default 0,
    failedCalls  integer      not null default 0
);

CREATE TABLE job_calls
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    job_id       bigint       not null REFERENCES jobs (id),
    callType     varchar(16)  not null,
    backend      varchar(255),
    model        varchar(255),
    status       varchar(16)  not null,
    startedAt    timestamp    not null,
    endedAt      timestamp,
    error        varchar(1000)
);

CREATE TABLE gpus
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    name         varchar(255) not null
, used_outside boolean not null default 0);

CREATE TABLE gpu_steps
(
    id             bigint        not null primary key,
    creation       timestamp,
    is_deleted     boolean       not null,
    modification   timestamp,
    uuid           varchar(36)   not null unique,
    name           varchar(255)  not null,
    url            varchar(2000) not null,
    method         varchar(16)   not null,
    headers        clob,
    body           clob,
    timeoutSeconds integer       not null default 0,
    waitSeconds    integer       not null default 0
);

CREATE TABLE gpu_locks
(
    id            bigint       not null primary key,
    creation      timestamp,
    is_deleted    boolean      not null,
    modification  timestamp,
    uuid          varchar(36)  not null unique,
    name          varchar(255) not null,
    gpu_id        bigint       not null REFERENCES gpus (id),
    maxConcurrent integer      not null default 0
);

CREATE TABLE gpu_lock_acquire_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

CREATE TABLE gpu_lock_release_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

CREATE TABLE permissions
(
    id              bigint      not null primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    permissionType  varchar(64) not null,
    holder_id       bigint,
    granted         boolean     not null default false
);

CREATE TABLE api_keys
(
    id              bigint       not null primary key,
    creation        timestamp,
    is_deleted      boolean      not null,
    modification    timestamp,
    uuid            varchar(36)  not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null,
    keyPrefix       varchar(32)  not null unique,
    secretHash      varchar(64)  not null
);

CREATE TABLE users_SEQ
(
    next_val bigint
);

CREATE TABLE resources_SEQ
(
    next_val bigint
);

CREATE TABLE settings_SEQ
(
    next_val bigint
);

CREATE TABLE ais_SEQ
(
    next_val bigint
);

CREATE TABLE protocols_SEQ
(
    next_val bigint
);

CREATE TABLE tags_SEQ
(
    next_val bigint
);

CREATE TABLE t2e_SEQ
(
    next_val bigint
);

CREATE TABLE usages_SEQ
(
    next_val bigint
);

CREATE TABLE jobs_SEQ
(
    next_val bigint
);

CREATE TABLE job_calls_SEQ
(
    next_val bigint
);

CREATE TABLE gpus_SEQ
(
    next_val bigint
);

CREATE TABLE gpu_steps_SEQ
(
    next_val bigint
);

CREATE TABLE gpu_locks_SEQ
(
    next_val bigint
);

CREATE TABLE permissions_SEQ
(
    next_val bigint
);

CREATE TABLE api_keys_SEQ
(
    next_val bigint
);

INSERT INTO users_SEQ (next_val) VALUES (1);

INSERT INTO resources_SEQ (next_val) VALUES (1);

INSERT INTO settings_SEQ (next_val) VALUES (1);

INSERT INTO ais_SEQ (next_val) VALUES (1);

INSERT INTO protocols_SEQ (next_val) VALUES (1);

INSERT INTO tags_SEQ (next_val) VALUES (1);

INSERT INTO t2e_SEQ (next_val) VALUES (1);

INSERT INTO usages_SEQ (next_val) VALUES (1);

INSERT INTO jobs_SEQ (next_val) VALUES (1);

INSERT INTO job_calls_SEQ (next_val) VALUES (1);

INSERT INTO gpus_SEQ (next_val) VALUES (1);

INSERT INTO gpu_steps_SEQ (next_val) VALUES (1);

INSERT INTO gpu_locks_SEQ (next_val) VALUES (1);

INSERT INTO permissions_SEQ (next_val) VALUES (1);

INSERT INTO api_keys_SEQ (next_val) VALUES (1);

CREATE INDEX user_is_deleted_idx
    on users (is_deleted);

CREATE INDEX ix_resources_object ON resources (clazz, objectId);

CREATE INDEX ix_resources_user_hash ON resources (userId, hash);

CREATE INDEX ix_resources_user_list ON resources (userId, is_deleted, creation);

CREATE INDEX resource_is_deleted_ix
    on resources (is_deleted);

CREATE INDEX ix_settings_key_user ON settings (key, userId);

CREATE INDEX ai_is_deleted_idx
    on ais (is_deleted);

CREATE INDEX ai_type_idx
    on ais (ai_type);

CREATE INDEX ix_ais_shared ON ais (shared, is_deleted);

CREATE INDEX ix_ais_user ON ais (userId, is_deleted);

CREATE INDEX ix_protocols_shared ON protocols (shared, is_deleted);

CREATE INDEX ix_protocols_user ON protocols (userId, is_deleted);

CREATE INDEX protocol_is_deleted_idx ON protocols (is_deleted);

CREATE INDEX ix_tags_user ON tags (userId, is_deleted);

CREATE INDEX ix_t2e_object ON t2e (objectId, clazz, negative);

CREATE INDEX ix_t2e_tag ON t2e (tag_id, clazz, negative);

CREATE INDEX ix_usages_user ON usages (userId, is_deleted);

CREATE UNIQUE INDEX ux_usages_ai_user ON usages (ai_id, userId);

CREATE INDEX ix_jobs_started ON jobs (startedAt);

CREATE INDEX ix_jobs_user ON jobs (userId, startedAt);

CREATE INDEX ix_job_calls_job ON job_calls (job_id, startedAt);

CREATE INDEX ix_gpu_locks_gpu ON gpu_locks (gpu_id);

CREATE INDEX ix_permissions_holder ON permissions (holder_id, permissionType, is_deleted);

CREATE INDEX ix_api_keys_owner ON api_keys (userId, is_deleted);

-- The always steps of a GPU lock, in order: they run before every job of the lock, whether the GPU holds it or not (before its acquire steps
-- when it does not), for what must be made sure of each time (another program on the same server may have loaded a model of its own).
CREATE TABLE gpu_lock_always_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

-- resources is an ExtendableEntity (V33 of the first application)
ALTER TABLE resources ADD COLUMN extendedContent blob;
ALTER TABLE resources ADD COLUMN _fulltext clob;

-- The card arbiter of a GPU (gpu-control's /gpu/lease): programs that share the card take turns through it. The token is encrypted with the
-- key of the installation. A lock says what the card must hold for it: models of the llama-server routers and containers.
ALTER TABLE gpus ADD COLUMN arbiter_url varchar(2000);
ALTER TABLE gpus ADD COLUMN arbiter_token clob;
ALTER TABLE gpu_locks ADD COLUMN card_models varchar(2000);
ALTER TABLE gpu_locks ADD COLUMN card_containers varchar(2000);

-- === LingoLLM ===

create table languages
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language        varchar(255),
    nameOverride    clob,
    userId          bigint
);

create table languages_SEQ
(
    next_val bigint
);
INSERT INTO languages_SEQ (next_val) VALUES (1);

create index ix_languages_user on languages (userId, is_deleted);

create table free_chats
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    userId          bigint
);

create table free_chats_SEQ
(
    next_val bigint
);
INSERT INTO free_chats_SEQ (next_val) VALUES (1);

create index ix_free_chats_language on free_chats (userId, language_id, is_deleted);

create table free_chat_messages
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    parentChat_id   bigint,
    parent_id       bigint,
    userId          bigint
);

create table free_chat_messages_SEQ
(
    next_val bigint
);
INSERT INTO free_chat_messages_SEQ (next_val) VALUES (1);

create index ix_free_chat_messages_chat on free_chat_messages (parentChat_id, creation);
create index ix_free_chat_messages_parent on free_chat_messages (parent_id);

create table tests
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    test_type       varchar(16) not null,
    userId          bigint
);

create table tests_SEQ
(
    next_val bigint
);
INSERT INTO tests_SEQ (next_val) VALUES (1);

create index ix_tests_language on tests (userId, language_id, is_deleted);

create table test_question_groups
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    ordinal         integer,
    parentTest_id   bigint,
    userId          bigint
);

create table test_question_groups_SEQ
(
    next_val bigint
);
INSERT INTO test_question_groups_SEQ (next_val) VALUES (1);

create index ix_test_question_groups_test on test_question_groups (parentTest_id, ordinal);

create table test_questions
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    ordinal         integer,
    parentTest_id   bigint,
    questionGroup_id bigint,
    userId          bigint
);

create table test_questions_SEQ
(
    next_val bigint
);
INSERT INTO test_questions_SEQ (next_val) VALUES (1);

create index ix_test_questions_test on test_questions (parentTest_id, ordinal);
create index ix_test_questions_group on test_questions (questionGroup_id, ordinal);

create table test_results
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    test_id         bigint,
    finished        boolean     not null,
    userId          bigint
);

create table test_results_SEQ
(
    next_val bigint
);
INSERT INTO test_results_SEQ (next_val) VALUES (1);

create index ix_test_results_test on test_results (test_id, creation);

create table test_question_results
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    testResult_id   bigint,
    question_id     bigint,
    userId          bigint
);

create table test_question_results_SEQ
(
    next_val bigint
);
INSERT INTO test_question_results_SEQ (next_val) VALUES (1);

create index ix_test_question_results_result on test_question_results (testResult_id, creation);
create index ix_test_question_results_question on test_question_results (question_id);

create table glyphs
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    name            varchar(16),
    script          varchar(16),
    srsLevel        varchar(16),
    nextReview      timestamp,
    lastReviewed    timestamp,
    reverseSrsLevel     varchar(16),
    reverseNextReview   timestamp,
    reverseLastReviewed timestamp,
    userId          bigint
);

create table glyphs_SEQ
(
    next_val bigint
);
INSERT INTO glyphs_SEQ (next_val) VALUES (1);

create index ix_glyphs_language on glyphs (userId, language_id, script, is_deleted, name);
create index ix_glyphs_review on glyphs (userId, language_id, is_deleted, nextReview);
create index ix_glyphs_reverse_review on glyphs (userId, language_id, is_deleted, reverseNextReview);

create table words
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    name            varchar(64),
    reading         varchar(64),
    level           varchar(16),
    srsLevel        varchar(16),
    nextReview      timestamp,
    lastReviewed    timestamp,
    reverseSrsLevel     varchar(16),
    reverseNextReview   timestamp,
    reverseLastReviewed timestamp,
    userId          bigint
);

create table words_SEQ
(
    next_val bigint
);
INSERT INTO words_SEQ (next_val) VALUES (1);

create index ix_words_language on words (userId, language_id, is_deleted, name);
create index ix_words_review on words (userId, language_id, is_deleted, nextReview);
create index ix_words_reverse_review on words (userId, language_id, is_deleted, reverseNextReview);

create table decks
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    name            varchar(255),
    userId          bigint
);

create table decks_SEQ
(
    next_val bigint
);
INSERT INTO decks_SEQ (next_val) VALUES (1);

create index ix_decks_language on decks (userId, language_id, is_deleted);

create table user_notes
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    title           varchar(255),
    userId          bigint
);

create table user_notes_SEQ
(
    next_val bigint
);
INSERT INTO user_notes_SEQ (next_val) VALUES (1);

create index ix_user_notes_language on user_notes (userId, language_id, is_deleted);

create table deck_cards
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    parentDeck_id   bigint,
    type            varchar(16),
    script          varchar(16),
    direction       varchar(16),
    name            varchar(255),
    reading         varchar(64),
    ordinal         integer,
    userId          bigint
);

create table deck_cards_SEQ
(
    next_val bigint
);
INSERT INTO deck_cards_SEQ (next_val) VALUES (1);

create index ix_deck_cards_deck on deck_cards (parentDeck_id, ordinal);
create index ix_deck_cards_language on deck_cards (userId, language_id, is_deleted);

create table grammar_points
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    name            varchar(255),
    level           varchar(16),
    srsLevel        varchar(16),
    nextReview      timestamp,
    lastReviewed    timestamp,
    userId          bigint
);

create table grammar_points_SEQ
(
    next_val bigint
);
INSERT INTO grammar_points_SEQ (next_val) VALUES (1);

create index ix_grammar_points_language on grammar_points (userId, language_id, is_deleted, name);
create index ix_grammar_points_review on grammar_points (userId, language_id, is_deleted, nextReview);

create table daily_statistics
(
    id                bigint      not null
        primary key,
    creation          timestamp,
    is_deleted        boolean     not null,
    modification      timestamp,
    uuid              varchar(36) not null
        unique,
    extendedContent   blob,
    _fulltext         clob,
    language_id       bigint,
    day               varchar(10),
    logins            integer     not null,
    lessons           integer     not null,
    wordSrsChanges    integer     not null,
    glyphSrsChanges   integer     not null,
    grammarSrsChanges integer     not null,
    userId            bigint
);

create table daily_statistics_SEQ
(
    next_val bigint
);
INSERT INTO daily_statistics_SEQ (next_val) VALUES (1);

create index ix_daily_statistics_language on daily_statistics (userId, language_id, is_deleted, day);

create table lessons
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    day             varchar(10),
    kind            varchar(16),
    test_id         bigint,
    chat_id         bigint,
    finished        boolean     not null,
    userId          bigint
);

create table lessons_SEQ
(
    next_val bigint
);
INSERT INTO lessons_SEQ (next_val) VALUES (1);

create index ix_lessons_language on lessons (userId, language_id, is_deleted, day);

-- The history of the reviews: one row per graded answer (Study tab, lessons, the random test). Real columns, because
-- the history is counted and filtered in SQL (how often an item was answered right). item_id is a loose link to the
-- word, glyph or grammar point (null for a deck copy of a default item), copyId to the deck card of a copy.
create table review_records
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    itemType        varchar(16),
    itemId          bigint,
    copyId          bigint,
    direction       varchar(16),
    grade           varchar(16),
    correct         boolean     not null,
    levelBefore     varchar(16),
    levelAfter      varchar(16),
    reviewed        timestamp,
    source          varchar(16),
    userId          bigint
);

create table review_records_SEQ
(
    next_val bigint
);
INSERT INTO review_records_SEQ (next_val) VALUES (1);

create index ix_review_records_item on review_records (userId, language_id, is_deleted, itemType, itemId);
create index ix_review_records_reviewed on review_records (userId, language_id, is_deleted, reviewed);

-- The stories of the Fiction tab; their questions are a test (test_id) that belongs to the story.
create table stories
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    language_id     bigint,
    title           varchar(255),
    level           varchar(16),
    test_id         bigint,
    userId          bigint
);

create table stories_SEQ
(
    next_val bigint
);
INSERT INTO stories_SEQ (next_val) VALUES (1);

create index ix_stories_language on stories (userId, language_id, is_deleted);
