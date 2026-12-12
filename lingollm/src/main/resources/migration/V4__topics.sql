-- Topics (the tab Topics): a plan of lessons the model wrote about what the learner chose; the plan, the step the
-- learner is at and the errors are extended attributes. The lessons of a topic are lessons of the kind TOPIC that name
-- their topic.
create table complex_topics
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
    finished        boolean     not null,
    userId          bigint
);

create table complex_topics_SEQ
(
    next_val bigint
);
INSERT INTO complex_topics_SEQ (next_val) VALUES (1);

create index ix_complex_topics_language on complex_topics (userId, language_id, is_deleted);

alter table lessons add column topic_id bigint;

create index ix_lessons_topic on lessons (topic_id);
