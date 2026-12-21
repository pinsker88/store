using Store.Api.Services;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class TicketsEndpoints
{
    // Better customers get a faster answer.
    private static readonly Dictionary<string, (string Priority, int Hours)> Service = new()
    {
        ["GOLD"] = ("HIGH", 4),
        ["SILVER"] = ("NORMAL", 24),
        ["BRONZE"] = ("LOW", 72),
    };

    private static readonly Dictionary<string, string[]> Next = new()
    {
        ["OPEN"] = ["IN_PROGRESS", "RESOLVED"],
        ["IN_PROGRESS"] = ["RESOLVED"],
        ["RESOLVED"] = ["OPEN", "CLOSED"],
        ["CLOSED"] = [],
    };

    private static readonly string[] Statuses = [.. Next.Keys];

    private static async Task<TicketWithComments> GetTicket(ISql db, string id)
    {
        var ticket = await Records.FindById<TicketWithComments>(db, "tickets", id);
        ticket.Comments = await db.Many<TicketComment>(
            "select id, author, body, created_at from ticket_comments where ticket_id = @id order by id", new { id = ticket.Id });
        return ticket;
    }

    public static void MapTickets(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/tickets");

        // Most urgent first. ?overdue=true gives unresolved tickets past their due time.
        r.MapGet("/", async (HttpContext ctx, Db db) =>
        {
            var query = ctx.Query();
            var status = Has(query, "status") ? RequireOneOf(query, "status", Statuses) : null;
            var overdue = (Has(query, "overdue") ? RequireOneOf(query, "overdue", "true", "false") : "false") == "true";
            return Ok(await db.Many<Ticket>(
                """
                select * from tickets where (@status::text is null or status = @status)
                  and (not @overdue or (status in ('OPEN', 'IN_PROGRESS') and due_at < now()))
                order by due_at, id
                """,
                new { status, overdue }));
        });

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            var buyerId = RequireId(body, "buyerId");
            long? orderId = Has(body, "orderId") ? RequireId(body, "orderId") : null;
            var subject = RequireString(body, "subject");

            var buyer = await Records.Lookup<Buyer>(db, "buyers", buyerId, "Buyer");
            if (orderId is { } oid)
            {
                var order = await Records.Lookup<Order>(db, "orders", oid, "Order");
                if (order.BuyerId != buyerId) throw Errors.NotFound("Order not found");
            }
            var (priority, hours) = Service[Loyalty.TierOf(buyer).Name];
            var ticket = await db.Insert<Ticket>("tickets", new Dictionary<string, object?>
            {
                ["buyerId"] = buyerId,
                ["orderId"] = orderId,
                ["subject"] = subject,
                ["priority"] = priority,
                ["dueAt"] = DateTimeOffset.UtcNow.AddHours(hours),
            });
            return Created(await GetTicket(db, ticket.Id.ToString()));
        });

        r.MapGet("/{id}", async (string id, Db db) => Ok(await GetTicket(db, id)));

        r.MapPut("/{id}/status", async (string id, HttpContext ctx, Db db) =>
        {
            var ticketId = Records.ParseId(id);
            var status = RequireOneOf(RequireBody(ctx.Body()), "status", Statuses);
            await db.Tx(async tx =>
            {
                var ticket = await Records.Lookup<Ticket>(tx, "tickets", ticketId, "Ticket", true);
                if (!Next[ticket.Status].Contains(status))
                    throw Errors.Conflict($"Ticket is {ticket.Status} and cannot become {status}");
                await tx.Update<Ticket>("tickets", ticketId, new Dictionary<string, object?> { ["status"] = status });
            });
            return Ok(await GetTicket(db, id));
        });

        // A buyer's comment on a resolved ticket opens it again.
        r.MapPost("/{id}/comments", async (string id, HttpContext ctx, Db db) =>
        {
            var ticketId = Records.ParseId(id);
            var body = RequireBody(ctx.Body());
            var author = RequireOneOf(body, "author", "BUYER", "AGENT");
            var text = RequireString(body, "body");
            await db.Tx(async tx =>
            {
                var ticket = await Records.Lookup<Ticket>(tx, "tickets", ticketId, "Ticket", true);
                if (ticket.Status == "CLOSED") throw Errors.Conflict("Ticket is closed");
                await tx.Exec(
                    "insert into ticket_comments (ticket_id, author, body) values (@ticketId, @author, @text)",
                    new { ticketId, author, text });
                if (author == "BUYER" && ticket.Status == "RESOLVED")
                    await tx.Update<Ticket>("tickets", ticketId, new Dictionary<string, object?> { ["status"] = "OPEN" });
            });
            return Created(await GetTicket(db, id));
        });
    }
}
