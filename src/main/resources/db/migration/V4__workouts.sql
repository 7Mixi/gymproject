CREATE TABLE workouts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES accounts (id),
    performed_on DATE NOT NULL,
    notes VARCHAR(2000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX workouts_owner_date_idx ON workouts (owner_id, performed_on DESC, id DESC);

CREATE TABLE workout_exercises (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workout_id BIGINT NOT NULL REFERENCES workouts (id) ON DELETE CASCADE,
    exercise_id BIGINT NOT NULL REFERENCES exercises (id),
    exercise_name_snapshot VARCHAR(100) NOT NULL,
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 49),
    UNIQUE (workout_id, position),
    UNIQUE (workout_id, exercise_id)
);

CREATE TABLE workout_sets (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    workout_exercise_id BIGINT NOT NULL REFERENCES workout_exercises (id) ON DELETE CASCADE,
    position INTEGER NOT NULL CHECK (position BETWEEN 0 AND 19),
    reps INTEGER NOT NULL CHECK (reps BETWEEN 1 AND 100),
    weight_kg NUMERIC(6, 2) NOT NULL CHECK (weight_kg BETWEEN 0 AND 1000),
    UNIQUE (workout_exercise_id, position)
);
