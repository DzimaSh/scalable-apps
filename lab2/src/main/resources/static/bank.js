const el = id => document.getElementById(id);
const form = el('editor');
const fields = form.elements;
const date = value => value.split('-').reverse().join('.');
const money = value => value.toLocaleString('ru-RU', {minimumFractionDigits: 2, maximumFractionDigits: 2});
let state;

async function request(path, method = 'GET', body) {
  const response = await fetch('/api/' + path, {
    method, headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)
  });
  if (!response.ok) throw new Error(await response.text());
  if (response.status !== 204) return response.json();
}

function message(text, error = false) {
  el('status').className = error ? 'error' : 'ok';
  el('status').textContent = text;
}

function table(container, columns, rows, numeric = []) {
  const grid = document.createElement('table');
  const head = grid.createTHead().insertRow();
  for (const name of columns) {
    const th = document.createElement('th');
    th.textContent = name;
    head.append(th);
  }
  const body = grid.createTBody();
  for (const values of rows) {
    const row = body.insertRow();
    values.forEach((value, i) => {
      const cell = row.insertCell();
      if (numeric.includes(i)) cell.className = 'num';
      cell.append(value);
    });
  }
  el(container).replaceChildren(grid);
}

function button(label, action) {
  const node = document.createElement('button');
  node.className = 'secondary';
  node.textContent = label;
  node.onclick = action;
  return node;
}

async function showSchedule(c) {
  try {
    const plan = await request('contracts/' + c.id + '/schedule');
    el('scheduleTitle').textContent = 'График платежей · ' + c.number;
    table('payments', ['Дата', 'Долг, BYN', 'Проценты', 'Платёж', 'Остаток', 'Состояние'],
      plan.map(p => [date(p.date), money(p.principal), money(p.interest), money(p.total),
        money(p.remaining), p.date <= state.today ? 'Оплачен' : 'Ожидается']), [1, 2, 3, 4]);
    el('schedule').hidden = false;
    el('schedule').scrollIntoView();
  } catch (error) { message(error.message, true); }
}

function contractRow(c) {
  let action = 'Действует';
  if (c.card_account) action = button('График', () => showSchedule(c));
  if (c.product === 'DEMAND') action = button('Отозвать', () => {
    if (confirm('Вернуть вклад и начисленные проценты?')) {
      submit('contracts/' + c.id + '/recall', 'Вклад возвращён.');
    }
  });
  if (c.closed_on) action = 'Закрыт ' + date(c.closed_on);
  return [c.number, c.holder, c.title, date(c.start_date) + ' — ' + date(c.end_date),
    money(c.amount), money(c.rate) + ' %', money(c.balance), action];
}

async function refresh() {
  state = await request('bank');
  el('day').textContent = date(state.today);
  el('atm').hidden = !state.atm;
  el('schedule').hidden = true;
  const fund = state.accounts.find(a => a.code === '7327');
  el('metrics').replaceChildren();
  for (const [label, value] of [
    ['Фонд развития, BYN', money(fund.balance)],
    ['Действующие договоры', state.contracts.filter(c => !c.closed_on).length],
    ['Открытые счета', state.accounts.length]
  ]) {
    const box = document.createElement('div');
    const number = document.createElement('b');
    number.textContent = value;
    box.append(label, number);
    el('metrics').append(box);
  }
  table('list', ['Номер', 'Клиент', 'Программа', 'Период', 'Сумма, BYN', 'Ставка', 'Остаток', 'Действие'],
    state.contracts.map(contractRow), [4, 5, 6]);
  table('balances', ['Номер', 'Код', 'Назначение', 'Владелец', 'Тип', 'Дебет', 'Кредит', 'Сальдо'],
    state.accounts.map(a => [a.number, a.code, a.title, a.holder, a.kind,
      money(a.debit), money(a.credit), money(a.balance)]), [5, 6, 7]);
  const total = field => state.accounts.reduce((sum, a) => sum + Math.round(a[field] * 100), 0);
  const debit = total('debit'), credit = total('credit');
  el('totals').textContent = 'Дебет ' + money(debit / 100) + ' · Кредит ' + money(credit / 100)
    + (debit === credit ? ' · Обороты равны' : ' · Проверьте проводки');
  table('entries', ['Дата', 'Операция', 'Дебет', 'Кредит', 'Сумма, BYN'],
    state.journal.map(j => [date(j.day_date), j.description, j.debit, j.credit, money(j.amount)]), [4]);
}

function edit(open) {
  form.hidden = !open;
  el('new').hidden = open;
  el('list').hidden = open;
  el('schedule').hidden = true;
}

async function submit(path, success, body) {
  document.querySelectorAll('button').forEach(b => b.disabled = true);
  try {
    await request(path, 'POST', body);
    edit(false);
    await refresh();
    message(success);
  } catch (error) { message(error.message, true); }
  finally { document.querySelectorAll('button').forEach(b => b.disabled = false); }
}

function updateEnd() {
  const end = new Date(fields.start.value);
  const originalDay = end.getUTCDate();
  end.setUTCMonth(end.getUTCMonth() + Number(fields.months.value) + 1, 0);
  end.setUTCDate(Math.min(end.getUTCDate(), originalDay));
  fields.end.value = fields.months.validity.valid ? end.toISOString().slice(0, 10) : '';
}

function productChanged() {
  const selected = state.products.find(p => p.code === fields.product.value);
  fields.rate.value = selected.rate;
  fields.months.value = selected.months;
  updateEnd();
}

el('new').onclick = async () => {
  try {
    const clients = await request('clients');
    if (!clients.length) throw new Error('Сначала добавьте клиента в ЛР1.');
    form.reset();
    fields.clientId.replaceChildren(...clients.map(c =>
      new Option([c.lastName, c.firstName, c.middleName].join(' '), c.id)));
    fields.product.replaceChildren(...state.products.map(p => new Option(p.title, p.code)));
    fields.currency.replaceChildren(...state.currencies.map(c => new Option(c.code + ' · ' + c.title, c.code)));
    fields.start.value = state.today;
    productChanged();
    message('');
    edit(true);
  } catch (error) { message(error.message, true); }
};
fields.product.onchange = productChanged;
fields.months.oninput = updateEnd;
el('cancel').onclick = () => { edit(false); message(''); };
el('hide').onclick = () => el('schedule').hidden = true;
form.onsubmit = event => {
  event.preventDefault();
  const data = Object.fromEntries(new FormData(form));
  submit('contracts', 'Договор ' + data.number + ' заключён.', data);
};
el('close').onsubmit = event => {
  event.preventDefault();
  submit('close-day?days=' + el('days').value, 'Банковский день изменён. Обороты пересчитаны.');
};
for (const tab of document.querySelectorAll('[data-tab]')) {
  tab.onclick = () => {
    message('');
    for (const item of document.querySelectorAll('[data-tab]')) {
      item.setAttribute('aria-pressed', item === tab);
      el(item.dataset.tab).hidden = item !== tab;
    }
  };
}
refresh().catch(error => message(error.message, true));
