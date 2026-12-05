-- Translation exercises (the tab Translations): the sentences and answers are extended attributes.
create table translations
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
    topic           varchar(255),
    level           varchar(16),
    userId          bigint
);

create table translations_SEQ
(
    next_val bigint
);
INSERT INTO translations_SEQ (next_val) VALUES (1);

create index ix_translations_language on translations (userId, language_id, is_deleted);
