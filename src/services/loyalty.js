export const TIERS = [
  { name: 'GOLD', minSpendCents: 200_000, discountPercent: 5, pointsPerDollar: 3 },
  { name: 'SILVER', minSpendCents: 50_000, discountPercent: 2, pointsPerDollar: 2 },
  { name: 'BRONZE', minSpendCents: 0, discountPercent: 0, pointsPerDollar: 1 },
];

export const tierOf = (buyer) => TIERS.find((t) => buyer.lifetimeSpendCents >= t.minSpendCents);

// Takes payment from a locked buyer and returns the points earned, at the tier held before it.
export async function charge(tx, buyer, cents) {
  const points = Math.floor(cents / 100) * tierOf(buyer).pointsPerDollar;
  await tx.many(
    `update buyers set balance_cents = balance_cents - $2, lifetime_spend_cents = lifetime_spend_cents + $2,
       points = points + $3 where id = $1`,
    [buyer.id, cents, points],
  );
  return points;
}

// Gives money back and takes earned points away; points already spent are forgiven.
export async function refund(tx, buyerId, cents, points) {
  await tx.many(
    `update buyers set balance_cents = balance_cents + $2, lifetime_spend_cents = lifetime_spend_cents - $2,
       points = greatest(points - $3, 0) where id = $1`,
    [buyerId, cents, points],
  );
}

// segment: NEW (never bought), AT_RISK (nothing for 90 days), VIP (gold) or ACTIVE.
export async function profile(db, buyer) {
  const stats = await db.one(
    `select (select max(sold_at) from sales where buyer_id = $1) as last_sale_at,
       (select max(sold_at) < now() - interval '90 days' from sales where buyer_id = $1) as inactive,
       (select count(*) from orders where buyer_id = $1) as order_count,
       (select count(*) from tickets where buyer_id = $1 and status in ('OPEN', 'IN_PROGRESS')) as open_tickets`,
    [buyer.id],
  );
  const { inactive, ...counts } = stats;
  const tier = tierOf(buyer).name;
  let segment = 'ACTIVE';
  if (!stats.lastSaleAt) segment = 'NEW';
  else if (inactive) segment = 'AT_RISK';
  else if (tier === 'GOLD') segment = 'VIP';
  return {
    buyerId: buyer.id,
    tier,
    segment,
    points: buyer.points,
    lifetimeSpendCents: buyer.lifetimeSpendCents,
    ...counts,
  };
}
