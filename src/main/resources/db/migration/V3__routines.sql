CREATE TABLE routines (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES accounts (id),
    name VARCHAR(100) NOT NULL CHECK (btrim(name) <> ''),
    notes VARCHAR(2000)
);

CREATE INDEX routines_owner_id_idx ON routines (owner_id, id DESC);

CREATE TABLE routine_entries (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    routine_id BIGINT NOT NULL REFERENCES routines (id) ON DELETE CASCADE,
    exercise_id BIGINT NOT NULL REFERENCES exercises (id),
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 49),
    target_sets INTEGER NOT NULL CHECK (target_sets BETWEEN 1 AND 20),
    target_reps INTEGER NOT NULL CHECK (target_reps BETWEEN 1 AND 100),
    UNIQUE (routine_id, position),
    UNIQUE (routine_id, exercise_id)
);
