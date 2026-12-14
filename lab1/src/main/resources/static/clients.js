const byId = id => document.getElementById(id);
const form = document.querySelector('form');
const fields = form.elements;
let editingId;

async function request(path = '', method = 'GET', data) {
  const response = await fetch('/api/clients' + path, {
    method, headers: {'Content-Type': 'application/json'}, body: JSON.stringify(data)
  });
  if (!response.ok) throw new Error(await response.text());
  if (response.status !== 204) return response.json();
}

function showError(error) {
  byId('status').className = 'error';
  byId('status').textContent = error.message;
}

async function showList(message = '') {
  byId('editor').hidden = true;
  byId('list').hidden = false;
  byId('status').className = '';
  byId('status').textContent = message;
  const rows = byId('rows');
  rows.replaceChildren();
  for (const client of await request()) {
    const row = rows.insertRow();
    const name = [client.lastName, client.firstName, client.middleName].join(' ');
    const date = client.birthDate.split('-').reverse().join('.');
    for (const value of [name, date, client.city, client.mobilePhone || '—']) {
      row.insertCell().textContent = value;
    }
    const actions = row.insertCell();
    const edit = document.createElement('button');
    edit.textContent = 'Изменить';
    edit.className = 'secondary';
    edit.onclick = () => showEditor(client);
    const remove = document.createElement('button');
    remove.textContent = 'Удалить';
    remove.className = 'secondary';
    remove.onclick = async () => {
      if (!confirm('Удалить клиента «' + name + '»?')) return;
      try {
        await request('/' + client.id, 'DELETE');
        await showList('Клиент удалён.');
      } catch (error) {
        showError(error);
      }
    };
    actions.append(edit, ' ', remove);
  }
  if (!rows.children.length) rows.insertRow().insertCell().textContent = 'Клиентов пока нет.';
}

function showEditor(client = {}) {
  editingId = client.id;
  byId('heading').textContent = editingId ? 'Редактирование клиента' : 'Новый клиент';
  byId('list').hidden = true;
  byId('editor').hidden = false;
  byId('error').textContent = '';
  form.classList.remove('checked');
  form.reset();
  for (const input of form.querySelectorAll('[name]')) {
    if (input.type === 'checkbox') input.checked = !!client[input.name];
    else input.value = client[input.name] ?? '';
  }
  fields.birthDate.setCustomValidity('');
  fields.issueDate.min = '';
  fields.lastName.focus();
}

function validate() {
  // Снятый флажок означает «нет». В REST передаются оба значения, включая false.
  if (!fields.pensioner || fields.pensioner.disabled) {
    byId('error').textContent = 'Проверьте поле «Пенсионер».';
    return false;
  }
  const now = new Date();
  const today = new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  fields.birthDate.setCustomValidity(fields.birthDate.value >= today ? 'Укажите дату в прошлом.' : '');
  fields.issueDate.max = today;
  fields.issueDate.min = fields.birthDate.value;
  form.classList.add('checked');
  if (!form.checkValidity()) {
    const bad = form.querySelector(':invalid:not(fieldset)');
    const label = bad.labels[0].firstChild.textContent.replace('*', '').trim();
    byId('error').textContent = 'Проверьте поле «' + label + '». ' +
        (bad.placeholder ? 'Пример заполнения — ' + bad.placeholder : bad.validationMessage);
    bad.focus();
    return false;
  }
  return true;
}

form.onsubmit = async event => {
  event.preventDefault();
  if (!validate()) return;
  const data = Object.fromEntries(new FormData(form));
  data.pensioner = fields.pensioner.checked;
  data.income = data.income.replace(',', '.');
  for (const key of Object.keys(data)) if (data[key] === '') data[key] = null;
  byId('save').disabled = true;
  byId('error').textContent = '';
  try {
    await request(editingId ? '/' + editingId : '', editingId ? 'PUT' : 'POST', data);
    await showList('Клиент сохранён.').catch(showError);
  } catch (error) {
    byId('error').textContent = error.message;
  } finally {
    byId('save').disabled = false;
  }
};

async function init() {
  for (const name of ['lastName', 'firstName', 'middleName']) {
    fields[name].pattern = "\\p{L}+(?:[ '’\\-]\\p{L}+)*";
  }
  for (const input of [fields.homePhone, fields.mobilePhone]) {
    input.onchange = () => {
      input.value = input.value.replace(/^(?:\+?375)?(\d{2})(\d{3})(\d{2})(\d{2})$/, '+375 $1 $2-$3-$4');
    };
  }
  for (const input of [fields.passportSeries, fields.personalNumber]) {
    input.onchange = () => { input.value = input.value.toUpperCase(); };
  }
  const options = await request('/options');
  function fill(input, values) {
    input.add(new Option('Выберите…', ''));
    for (const value of values) input.add(new Option(value, value));
  }
  fill(fields.city, options.cities);
  fill(fields.registrationCity, options.cities);
  fill(fields.maritalStatus, options.statuses);
  fill(fields.citizenship, options.citizenships);
  fill(fields.disability, options.disabilities);
  byId('new').onclick = () => showEditor();
  byId('new').disabled = false;
  byId('cancel').onclick = () => showList().catch(showError);
  await showList();
}

init().catch(showError);
