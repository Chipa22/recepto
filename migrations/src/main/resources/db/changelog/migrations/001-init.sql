--liquibase formatted sql
--changeset recepto:001

CREATE TABLE recipes (
    id uuid PRIMARY KEY,
    author_id uuid NOT NULL,
    title varchar(150) NOT NULL CHECK (btrim(title) <> ''),
    ingredients text[] NOT NULL CHECK (cardinality(ingredients) BETWEEN 1 AND 100),
    steps text[] NOT NULL CHECK (cardinality(steps) BETWEEN 1 AND 100),
    cooking_minutes integer NOT NULL CHECK (cooking_minutes BETWEEN 1 AND 1440),
    image_url varchar(2048),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX recipes_feed ON recipes (created_at DESC, id DESC);
CREATE INDEX recipes_author ON recipes (author_id, created_at DESC, id DESC);

CREATE TABLE swipes (
    user_id uuid NOT NULL,
    recipe_id uuid NOT NULL REFERENCES recipes(id) ON DELETE CASCADE,
    liked boolean NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, recipe_id)
);

CREATE INDEX swipes_recipe ON swipes (recipe_id);
CREATE INDEX swipes_favorites ON swipes (user_id, updated_at DESC, recipe_id DESC) WHERE liked;
