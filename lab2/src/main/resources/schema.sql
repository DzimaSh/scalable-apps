create table business_day (day_date date not null);
insert into business_day values (current_date);

create table plan (
    code char(4) primary key,
    title varchar(100) not null,
    kind varchar(3) not null check (kind in ('А','П','А-П'))
);
insert into plan values
    ('1010','Касса банка','А'),
    ('1201','Корреспондентский счёт в НБ РБ','А'),
    ('7327','Фонд развития банка','П'),
    ('3404','Вклады физических лиц до востребования','П'),
    ('3414','Срочные вклады физических лиц','П'),
    ('3470','Начисленные проценты по вкладам до востребования','П'),
    ('3471','Начисленные проценты по срочным вкладам','П'),
    ('2400','Потребительские кредиты физическим лицам','А'),
    ('2470','Начисленные процентные доходы по кредитам','А'),
    ('3014','Текущие счета физических лиц','П');

create table currencies (code char(3) primary key, title varchar(40) not null);
insert into currencies values ('BYN','Белорусский рубль');

create table products (
    code varchar(10) primary key, title varchar(100) not null,
    rate decimal(5,2) not null, months int not null,
    principal char(4) references plan, interest char(4) references plan
);
insert into products values
    ('DEMAND','До востребования · ежемесячные проценты', 3.00, 12, '3404','3470'),
    ('FIXED','Безотзывный · выплата в конце срока', 11.80, 12, '3414','3471');

create table accounts (
    number char(13) primary key,
    code char(4) not null references plan,
    holder varchar(200) not null,
    debit decimal(20,2) default 0 not null,
    credit decimal(20,2) default 0 not null
);
create view balances as
    select a.*, p.title, p.kind,
        case p.kind when 'А' then debit - credit else credit - debit end as balance
    from accounts a join plan p on a.code = p.code;

create sequence contract_ids;
create table contracts (
    id bigint primary key, number varchar(24) unique not null,
    client_id bigint not null, product varchar(10) not null references products,
    currency char(3) not null references currencies, amount decimal(14,2) not null,
    rate decimal(5,2) not null, months int not null,
    start_date date not null, end_date date not null, closed_on date,
    principal char(13) not null references accounts,
    interest char(13) not null references accounts,
    card_account char(13) references accounts
);
create table journal (
    id bigint generated always as identity primary key,
    day_date date not null, description varchar(160) not null,
    debit char(13) references accounts, credit char(13) references accounts,
    amount decimal(20,2) not null check (amount > 0)
);
