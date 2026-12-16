--liquibase formatted sql
--changeset recepto:002

ALTER TABLE recipes
    ADD COLUMN calories integer CHECK (calories BETWEEN 0 AND 100000),
    ADD COLUMN difficulty text CHECK (difficulty IN ('easy', 'medium', 'hard')),
    ADD COLUMN category varchar(64),
    ADD COLUMN allergens text[] CHECK (cardinality(allergens) <= 32);

CREATE INDEX recipes_category ON recipes (category, created_at DESC, id DESC);
CREATE INDEX recipes_minutes ON recipes (cooking_minutes);
CREATE INDEX recipes_calories ON recipes (calories) WHERE calories IS NOT NULL;
