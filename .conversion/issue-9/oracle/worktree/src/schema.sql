-- Applied at every start, so each statement must be safe to repeat.
-- Money is in integer cents.

create table if not exists stores (
  id bigint generated always as identity primary key,
  name text not null,
  location text not null
);

create table if not exists categories (
  id bigint generated always as identity primary key,
  name text not null,
  constraint categories_name_key unique (name)
);

create table if not exists products (
  id bigint generated always as identity primary key,
  store_id bigint not null references stores,
  name text not null,
  price_cents bigint not null check (price_cents >= 0),
  stock bigint not null check (stock >= 0),
  sku text,
  category_id bigint references categories,
  reorder_level bigint not null default 0,
  constraint products_store_sku_key unique (store_id, sku)
);

create table if not exists stock_movements (
  id bigint generated always as identity primary key,
  product_id bigint not null references products on delete cascade,
  change bigint not null,
  reason text not null,
  created_at timestamptz not null default now()
);
create index if not exists stock_movements_product_idx on stock_movements (product_id);

create table if not exists buyers (
  id bigint generated always as identity primary key,
  name text not null,
  email text not null,
  balance_cents bigint not null check (balance_cents >= 0),
  points bigint not null default 0 check (points >= 0),
  lifetime_spend_cents bigint not null default 0
);
create unique index if not exists buyers_email_key on buyers (lower(email));

create table if not exists purchases (
  id bigint generated always as identity primary key,
  buyer_id bigint not null references buyers,
  product_id bigint not null references products,
  store_id bigint not null references stores,
  quantity bigint not null,
  unit_price_cents bigint not null,
  total_cents bigint not null,
  created_at timestamptz not null default now()
);

create table if not exists promotions (
  id bigint generated always as identity primary key,
  name text not null,
  type text not null check (type in ('PERCENT', 'BUY_X_GET_Y')),
  percent bigint,
  buy_quantity bigint,
  get_quantity bigint,
  category_id bigint references categories, -- null: every product
  starts_at timestamptz not null,
  ends_at timestamptz
);

create table if not exists coupons (
  code text primary key,
  amount_cents bigint not null,
  min_spend_cents bigint not null,
  usage_limit bigint not null,
  times_used bigint not null default 0,
  expires_at timestamptz
);

create table if not exists orders (
  id bigint generated always as identity primary key,
  buyer_id bigint not null references buyers,
  store_id bigint not null references stores,
  status text not null default 'PENDING' check (status in
    ('PENDING', 'PAID', 'READY', 'COMPLETED', 'CANCELLED', 'EXPIRED', 'RETURNED')),
  subtotal_cents bigint not null,
  promotion_discount_cents bigint not null,
  coupon_code text references coupons,
  coupon_discount_cents bigint not null,
  tier_discount_cents bigint not null,
  points_redeemed bigint not null,
  total_cents bigint not null,
  points_earned bigint not null default 0,
  refunded_cents bigint not null default 0,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  paid_at timestamptz,
  completed_at timestamptz
);
create index if not exists orders_buyer_idx on orders (buyer_id);

create table if not exists order_items (
  order_id bigint not null references orders,
  product_id bigint not null references products,
  quantity bigint not null,
  unit_price_cents bigint not null,
  discount_cents bigint not null,
  paid_cents bigint not null, -- this line's share of orders.total_cents
  returned_quantity bigint not null default 0,
  primary key (order_id, product_id)
);

create table if not exists tickets (
  id bigint generated always as identity primary key,
  buyer_id bigint not null references buyers,
  order_id bigint references orders,
  subject text not null,
  status text not null default 'OPEN' check (status in ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')),
  priority text not null,
  created_at timestamptz not null default now(),
  due_at timestamptz not null
);

create table if not exists ticket_comments (
  id bigint generated always as identity primary key,
  ticket_id bigint not null references tickets,
  author text not null check (author in ('BUYER', 'AGENT')),
  body text not null,
  created_at timestamptz not null default now()
);

-- Everything sold, net of returns: purchases plus the lines of paid orders.
create or replace view sales as
select buyer_id, store_id, product_id, quantity, total_cents, created_at as sold_at
from purchases
union all
select o.buyer_id, o.store_id, i.product_id,
       i.quantity - i.returned_quantity,
       i.paid_cents - i.paid_cents * i.returned_quantity / i.quantity,
       o.paid_at
from orders o
join order_items i on i.order_id = o.id
where o.status in ('PAID', 'READY', 'COMPLETED', 'RETURNED');
