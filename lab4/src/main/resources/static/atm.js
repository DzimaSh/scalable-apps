const el = id => document.getElementById(id);
const money = amount => amount.toLocaleString('ru-RU', { minimumFractionDigits: 2 }) + ' BYN';
let card = '';
let authorized = false;
let transaction = {};

function show(screen, message = '', error = false) {
  for (const page of document.querySelectorAll('#atm form, #atm section')) {
    page.hidden = page.id !== screen;
  }
  el('message').textContent = message;
  el('message').className = error ? 'error' : '';
  el('cardHint').textContent = card ? 'Карта •••• ' + card.slice(-4) : 'Учебные операции в BYN';
  el('eject').hidden = !card;
  el('back').hidden = !['cash', 'mobile', 'confirm', 'result'].includes(screen);
  el(screen).querySelector('input, select, button').focus();
}

function reset() {
  transaction = {};
  el('summary').textContent = '';
  el('receipt').textContent = '';
  for (const form of document.forms) form.reset();
}

async function send(data) {
  el('atm').inert = true;
  el('message').textContent = 'Запрос в банк…';
  try {
    const response = await fetch('/api/atm', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ card, ...data })
    });
    if (response.status === 204) return {};
    const reply = await response.json();
    if (!response.ok && !reply.message) reply.message = 'Банк отклонил запрос.';
    return reply;
  } catch {
    return { message: 'Банк не отвечает. Проверьте остаток перед повторной операцией.' };
  } finally {
    el('atm').inert = false;
  }
}

el('insert').onsubmit = event => {
  event.preventDefault();
  card = el('card').value.replaceAll(' ', '');
  el('card').value = '';
  show('login');
};

el('login').onsubmit = async event => {
  event.preventDefault();
  const pin = el('pin').value;
  el('pin').value = '';
  const reply = await send({ operation: 'AUTH', pin });
  if (reply.remaining === 0) {
    card = '';
    reset();
    show('insert', 'Три ошибки ввода. Работа завершена, карта возвращена.', true);
  } else if (reply.message) {
    const left = reply.remaining ? ' Осталось попыток — ' + reply.remaining : '';
    show('login', reply.message + left, true);
  } else {
    authorized = true;
    proceed();
  }
};

for (const button of document.querySelectorAll('[data-operation]')) {
  button.onclick = () => {
    transaction = { operation: button.dataset.operation };
    if (authorized) proceed();
    else show('login', 'Для новой операции повторите PIN-код.');
  };
}

function proceed() {
  switch (transaction.operation) {
    case 'WITHDRAW': return show('cash');
    case 'PAYMENT': return show('mobile');
    case 'BALANCE':
    case 'DEPOSIT': return complete();
    default: show('menu');
  }
}

el('cash').onsubmit = event => {
  event.preventDefault();
  transaction.amount = el('cashAmount').value;
  complete();
};

el('mobile').onsubmit = event => {
  event.preventDefault();
  const amount = el('paymentAmount').value.replace(',', '.');
  if (Number(amount) <= 0) return show('mobile', 'Сумма должна быть больше нуля.', true);
  Object.assign(transaction, { operator: el('operator').value, phone: el('phone').value, amount });
  el('summary').textContent = [transaction.operator, transaction.phone, money(Number(amount))].join(' · ');
  show('confirm');
};

el('edit').onclick = () => show('mobile');
el('pay').onclick = complete;

async function complete() {
  const operation = transaction.operation;
  authorized = false;
  const reply = await send(transaction);
  reset();
  if (reply.message) return show('menu', reply.message, true);
  const payment = operation === 'PAYMENT';
  el('outcome').textContent = payment ? 'Платёж выполнен'
    : operation === 'WITHDRAW' ? 'Выдано ' + money(reply.amount) : 'Состояние счёта';
  const lines = ['Учебный банк · Банкомат', reply.day + ' · ' + reply.card, reply.action];
  if (reply.amount !== null) lines.push('Сумма ' + money(reply.amount));
  lines.push('Остаток ' + money(reply.balance));
  el('receipt').textContent = lines.join('\n');
  show('result');
  if (payment) window.print();
}

el('print').onclick = () => window.print();
el('back').onclick = () => {
  reset();
  show('menu');
};
el('eject').onclick = async () => {
  await send({ operation: 'EJECT' });
  card = '';
  authorized = false;
  reset();
  show('insert', 'Карта возвращена.');
};
show('insert');
