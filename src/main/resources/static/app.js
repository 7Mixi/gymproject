const byId = id => document.getElementById(id);
const panel = byId('panel');
const auth = byId('auth-form');
let account;
let registering = false;

function node(tag, value) {
    const element = document.createElement(tag);
    if (value !== undefined) element.textContent = value;
    return element;
}

async function request(path, { method = 'GET', body } = {}) {
    const headers = {};
    if (method !== 'GET') {
        const csrf = await request('/api/auth/csrf');
        headers[csrf.headerName] = csrf.token;
    }
    if (body !== undefined) {
        headers['Content-Type'] = body instanceof URLSearchParams
            ? 'application/x-www-form-urlencoded' : 'application/json';
    }
    const response = await fetch(path, {
        method, headers,
        body: body === undefined || body instanceof URLSearchParams ? body : JSON.stringify(body)
    });
    if (response.status === 204) return;
    const result = await response.json().catch(() => null);
    if (response.ok) return result;
    if (response.status === 401 && account && path !== '/api/auth/login') {
        showLogin('Your session ended. Sign in again.');
    }
    const details = Object.values(result?.fieldErrors ?? {});
    throw new Error([result?.message ?? ('Request failed (' + response.status + ').'), ...details].join(' '));
}

function button(text, action, type = 'button') {
    const control = node('button', text);
    control.type = type;
    if (action) control.addEventListener('click', action);
    return control;
}

function label(text, input) {
    const wrapper = node('label', text);
    wrapper.append(input);
    return wrapper;
}

function input(name, value = '', attributes = {}) {
    const control = node('input');
    Object.assign(control, { name, ...attributes, value });
    return control;
}

function errorLine() {
    const error = node('p');
    error.className = 'error';
    error.setAttribute('role', 'alert');
    return error;
}

function submit(form, error, action) {
    form.addEventListener('submit', async event => {
        event.preventDefault();
        const control = form.querySelector('[type="submit"]');
        control.disabled = true;
        error.textContent = '';
        try { await action(); }
        catch (failure) { error.textContent = failure.message; }
        finally { control.disabled = false; }
    });
}

function formActions(form, title, action, cancel, saveText = 'Save') {
    const save = button(saveText, null, 'submit');
    save.className = 'primary';
    const actions = node('div');
    actions.className = 'actions';
    actions.append(save);
    if (cancel) actions.append(button('Cancel', cancel));
    const error = errorLine();
    form.prepend(node('h3', title));
    form.append(actions, error);
    submit(form, error, action);
}

function showLogin(message = '') {
    account = null;
    panel.replaceChildren();
    byId('tracker').hidden = true;
    byId('account').hidden = true;
    byId('auth').hidden = false;
    auth.reset();
    setAuthMode(false);
    byId('status').textContent = message;
}

function setAuthMode(mode) {
    registering = mode;
    byId('auth-title').textContent = mode ? 'Register' : 'Sign in';
    byId('auth-submit').textContent = mode ? 'Register' : 'Sign in';
    byId('auth-switch').textContent = mode ? 'Back to sign in' : 'Create an account';
    auth.elements.password.autocomplete = mode ? 'new-password' : 'current-password';
    auth.querySelector('.error').textContent = '';
}

function showTracker(user) {
    account = user;
    byId('username').textContent = user.username + ' (' + user.role + ')';
    byId('auth').hidden = true;
    byId('account').hidden = false;
    byId('tracker').hidden = false;
    byId('status').textContent = '';
    openSection('Exercises');
}

byId('auth-switch').onclick = () => setAuthMode(!registering);
submit(auth, auth.querySelector('.error'), async () => {
    const credentials = Object.fromEntries(new FormData(auth));
    if (registering) {
        await request('/api/auth/register', { method: 'POST', body: credentials });
    }
    await request('/api/auth/login', { method: 'POST', body: new URLSearchParams(credentials) });
    const user = await request('/api/auth/me');
    auth.reset();
    showTracker(user);
});
byId('logout').onclick = async () => {
    try {
        await request('/api/auth/logout', { method: 'POST' });
        showLogin('Signed out.');
    } catch (error) { if (account) byId('status').textContent = error.message; }
};

const navigation = [...document.querySelectorAll('[data-section]')];
navigation.forEach(control => control.onclick = () => openSection(control.dataset.section));

function openSection(section, page = 0) {
    navigation.forEach(control => {
        if (control.dataset.section === section) control.setAttribute('aria-current', 'page');
        else control.removeAttribute('aria-current');
    });
    const view = node('div');
    const content = node('div');
    const error = errorLine();
    view.append(node('h2', section), error, content);
    const loading = node('p', 'Loading…');
    loading.setAttribute('role', 'status');
    view.append(loading);
    panel.replaceChildren(view);
    const render = { Exercises: renderExercises, Routines: renderRoutines,
        Workouts: renderWorkouts, Progress: renderProgress }[section];
    const active = () => panel.firstElementChild === view;
    render(content, page, error, active)
        .catch(failure => { error.textContent = failure.message; })
        .finally(() => loading.remove());
}

function table(headers, rows, empty) {
    if (!rows.length) return node('p', empty);
    const wrap = node('div');
    wrap.className = 'table-wrap';
    const grid = node('table');
    const heading = grid.createTHead().insertRow();
    for (const title of headers) {
        const cell = node('th', title);
        cell.scope = 'col';
        heading.append(cell);
    }
    const body = grid.createTBody();
    for (const values of rows) {
        const row = body.insertRow();
        for (const value of values) {
            const cell = row.insertCell();
            if (value instanceof Node) cell.append(value);
            else cell.textContent = value;
        }
    }
    wrap.append(grid);
    return wrap;
}

function actions(...controls) {
    const group = node('div');
    group.className = 'actions';
    group.append(...controls);
    return group;
}

function pager(container, page, section) {
    if (page.totalPages < 2 && page.page === 0) return;
    const previous = button('Previous', () => openSection(section, page.page - 1));
    const next = button('Next', () => openSection(section, page.page + 1));
    previous.disabled = page.page === 0;
    next.disabled = page.page + 1 >= page.totalPages;
    container.append(actions(previous, node('span', 'Page ' + (page.page + 1)), next));
}

async function removeItem(path, message, error, active, refresh) {
    if (!window.confirm(message)) return;
    error.textContent = '';
    try {
        await request(path, { method: 'DELETE' });
        if (active()) refresh();
    } catch (failure) { error.textContent = failure.message; }
}

async function exerciseCatalog(includeArchived = false) {
    const suffix = '&size=100&includeArchived=' + (includeArchived && account?.role === 'ADMIN');
    const first = await request('/api/exercises?page=0' + suffix);
    const exercises = [...first.content];
    for (let page = 1; page < first.totalPages; page++) {
        const result = await request('/api/exercises?page=' + page + suffix);
        exercises.push(...result.content);
    }
    return exercises;
}

async function renderExercises(container, pageNumber, error, active) {
    const page = await request('/api/exercises?page=' + pageNumber);
    const admin = account?.role === 'ADMIN';
    const editor = node('div');
    function edit(exercise) {
        const form = node('form');
        const fields = [['name', 'Name', 100], ['muscleGroup', 'Muscle group', 50], ['equipment', 'Equipment', 50]];
        for (const [name, title, maxLength] of fields) {
            form.append(label(title, input(name, exercise?.[name], { required: true, maxLength })));
        }
        formActions(form, exercise ? 'Edit exercise' : 'Add exercise', async () => {
            const body = Object.fromEntries(new FormData(form));
            await request('/api/exercises' + (exercise ? '/' + exercise.id : ''),
                { method: exercise ? 'PUT' : 'POST', body });
            if (active()) openSection('Exercises', pageNumber);
        }, resetEditor);
        editor.replaceChildren(form);
        form.elements.name.focus();
    }
    function resetEditor() {
        editor.replaceChildren(button('Add exercise', () => edit()));
        editor.firstElementChild.focus();
    }
    if (admin) {
        editor.append(button('Add exercise', () => edit()));
        container.append(editor);
    }
    const rows = page.content.map(exercise => {
        const values = [exercise.name, exercise.muscleGroup, exercise.equipment];
        if (admin) values.push(actions(button('Edit', () => edit(exercise)), button('Archive', () =>
            removeItem('/api/exercises/' + exercise.id, 'Archive this exercise?', error, active, () =>
                openSection('Exercises', page.content.length === 1 ? Math.max(0, pageNumber - 1) : pageNumber)))));
        return values;
    });
    container.append(table(['Exercise', 'Muscle group', 'Equipment', ...(admin ? ['Actions'] : [])],
        rows, 'No active exercises yet.'));
    pager(container, page, 'Exercises');
}

function exercisePicker(catalog, selected) {
    const picker = node('select');
    picker.name = 'exerciseId';
    picker.required = true;
    picker.append(new Option('Choose an exercise', ''));
    for (const exercise of catalog) {
        picker.append(new Option(exercise.name + (exercise.archived ? ' (archived)' : ''), exercise.id));
    }
    picker.value = selected ?? '';
    return picker;
}

function entryBox(title) {
    const row = node('fieldset');
    row.append(node('legend', title));
    return row;
}

function fields(...labels) {
    const line = node('div');
    line.className = 'fields';
    line.append(...labels);
    return line;
}

function notes(value = '') {
    const control = node('textarea');
    control.name = 'notes';
    control.rows = 2;
    control.maxLength = 2000;
    control.value = value ?? '';
    return label('Notes (optional)', control);
}

async function renderRoutines(container, pageNumber, error, active) {
    const [page, catalog] = await Promise.all([request('/api/routines?page=' + pageNumber), exerciseCatalog(true)]);
    const available = catalog.filter(exercise => !exercise.archived);
    const names = new Map(catalog.map(exercise => [exercise.id, exercise.name + (exercise.archived ? ' (archived)' : '')]));
    const editor = node('div');
    const details = node('div');
    function resetEditor() {
        editor.replaceChildren(button('Add routine', () => edit()));
        if (!available.length) {
            editor.firstElementChild.disabled = true;
            editor.append(node('p', 'An admin must add an exercise before you can create a routine.'));
        }
    }
    function edit(routine) {
        const form = node('form');
        const entries = node('div');
        form.append(label('Name', input('name', routine?.name, { required: true, maxLength: 100 })),
            notes(routine?.notes), entries);
        function add(entry) {
            const row = entryBox('Routine exercise');
            const retained = entry && !available.some(exercise => exercise.id === entry.exerciseId)
                ? catalog.find(exercise => exercise.id === entry.exerciseId)
                    ?? { id: entry.exerciseId, name: 'Exercise #' + entry.exerciseId, archived: true }
                : null;
            const options = retained ? [...available, retained] : available;
            row.append(fields(label('Exercise', exercisePicker(options, entry?.exerciseId)),
                label('Target sets', input('targetSets', entry?.targetSets ?? 3,
                    { type: 'number', min: 1, max: 20, required: true })),
                label('Target reps', input('targetReps', entry?.targetReps ?? 10,
                    { type: 'number', min: 1, max: 100, required: true }))),
                button('Remove exercise', () => row.remove()));
            entries.append(row);
        }
        if (routine) routine.exercises.forEach(add);
        else add();
        form.append(button('Add exercise row', () => add()));
        formActions(form, routine ? 'Edit routine' : 'Add routine', async () => {
            const body = {
                name: form.elements.name.value,
                notes: form.elements.notes.value,
                exercises: [...entries.children].map(row => ({
                    exerciseId: Number(row.querySelector('select').value),
                    targetSets: Number(row.querySelector('[name=targetSets]').value),
                    targetReps: Number(row.querySelector('[name=targetReps]').value)
                }))
            };
            await request('/api/routines' + (routine ? '/' + routine.id : ''),
                { method: routine ? 'PUT' : 'POST', body });
            if (active()) openSection('Routines', pageNumber);
        }, () => { resetEditor(); editor.firstElementChild.focus(); });
        editor.replaceChildren(form);
        form.elements.name.focus();
    }
    async function read(routine, editing) {
        error.textContent = '';
        try {
            const value = await request('/api/routines/' + routine.id);
            if (!active()) return;
            if (editing) edit(value);
            else {
                const list = node('ul');
                for (const entry of value.exercises) {
                    list.append(node('li', (names.get(entry.exerciseId) ?? 'Exercise #' + entry.exerciseId)
                        + ' — ' + entry.targetSets + ' sets × ' + entry.targetReps + ' reps'));
                }
                details.replaceChildren(node('h3', value.name), node('p', value.notes || 'No notes.'), list);
            }
        } catch (failure) { error.textContent = failure.message; }
    }
    resetEditor();
    container.append(editor, table(['Routine', 'Exercises', 'Actions'], page.content.map(routine => [
        routine.name, routine.exercises.length,
        actions(button('Open', () => read(routine, false)), button('Edit', () => read(routine, true)),
            button('Delete', () => removeItem('/api/routines/' + routine.id, 'Delete this routine?', error,
                active, () => openSection('Routines', page.content.length === 1 ? Math.max(0, pageNumber - 1) : pageNumber))))
    ]), 'No routines yet.'), details);
    pager(container, page, 'Routines');
}

const today = () => new Date().toISOString().slice(0, 10);

async function renderWorkouts(container, pageNumber, error, active) {
    const [page, available] = await Promise.all([request('/api/workouts?page=' + pageNumber), exerciseCatalog()]);
    const editor = node('div');
    const details = node('div');
    function logWorkout() {
        const form = node('form');
        const entries = node('div');
        form.append(label('Workout date', input('performedOn', today(), { type: 'date', required: true, max: today() })),
            notes(), entries);
        function addExercise() {
            const row = entryBox('Workout exercise');
            const sets = node('div');
            function addSet() {
                const line = fields(
                    label('Reps', input('reps', 10, { type: 'number', min: 1, max: 100, required: true })),
                    label('Weight (kg)', input('weightKg', 0,
                        { type: 'number', min: 0, max: 1000, step: .01, required: true }))
                );
                line.append(button('Remove set', () => line.remove()));
                sets.append(line);
            }
            sets.className = 'sets';
            row.append(label('Exercise', exercisePicker(available)), sets,
                actions(button('Add set', addSet), button('Remove exercise', () => row.remove())));
            addSet();
            entries.append(row);
        }
        addExercise();
        form.append(button('Add exercise row', addExercise));
        formActions(form, 'Log workout', async () => {
            const body = { performedOn: form.elements.performedOn.value, notes: form.elements.notes.value,
                exercises: [...entries.children].map(row => ({
                    exerciseId: Number(row.querySelector('select').value),
                    sets: [...row.querySelector('.sets').children].map(line => ({
                        reps: Number(line.querySelector('[name=reps]').value),
                        weightKg: Number(line.querySelector('[name=weightKg]').value)
                    }))
                })) };
            await request('/api/workouts', { method: 'POST', body });
            if (active()) openSection('Workouts');
        }, resetEditor);
        editor.replaceChildren(form);
        form.elements.performedOn.focus();
    }
    function resetEditor() {
        const log = button('Log workout', logWorkout);
        log.disabled = !available.length;
        editor.replaceChildren(log);
        if (!available.length) editor.append(node('p', 'An admin must add an exercise before you can log a workout.'));
    }
    function showWorkout(workout) {
        const list = node('ul');
        for (const exercise of workout.exercises) {
            list.append(node('li', exercise.exerciseName + ': '
                + exercise.sets.map(set => set.reps + ' reps × ' + set.weightKg + ' kg').join(', ')));
        }
        details.replaceChildren(node('h3', 'Workout on ' + workout.performedOn),
            node('p', workout.notes || 'No notes.'), list);
    }
    resetEditor();
    container.append(editor, table(['Date', 'Exercises', 'Actions'], page.content.map(workout => [
        workout.performedOn, workout.exercises.length, button('Open', () => showWorkout(workout))
    ]), 'No workouts logged yet.'), details);
    pager(container, page, 'Workouts');
}

async function renderProgress(container) {
    const catalog = await exerciseCatalog(true);
    if (!catalog.length) {
        container.append(node('p', 'No exercises available.'));
        return;
    }
    const date = today();
    const picker = exercisePicker(catalog);
    const from = input('from', date.slice(0, 8) + '01', { type: 'date', required: true });
    const to = input('to', date, { type: 'date', required: true });
    const form = node('form');
    const results = node('div');
    results.setAttribute('aria-live', 'polite');
    form.append(label('Exercise', picker), fields(label('From', from), label('To', to)));
    formActions(form, 'Exercise progress', async () => {
        results.replaceChildren();
        const query = new URLSearchParams({ from: from.value, to: to.value });
        const result = await request('/api/progress/exercises/' + picker.value + '?' + query);
        const list = node('dl');
        for (const [title, value] of [['Workout count', result.workoutCount],
            ['Total training volume', result.totalVolume + ' kg'],
            ['Maximum weight', result.maxWeightKg == null ? '—' : result.maxWeightKg + ' kg']]) {
            list.append(node('dt', title), node('dd', value));
        }
        results.replaceChildren(list);
    }, null, 'Show progress');
    container.append(form, results);
}

request('/api/auth/me').then(showTracker).catch(error => {
    showLogin(error.message === 'Authentication required.' ? '' : error.message);
});
