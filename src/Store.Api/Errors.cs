namespace Store.Api;

// An error the client caused; its message is sent as { "error": message }.
public class HttpError(int status, string message) : Exception(message)
{
    public int Status { get; } = status;
}

public static class Errors
{
    public static HttpError BadRequest(string message) => new(400, message);
    public static HttpError NotFound(string message = "Not found") => new(404, message);
    public static HttpError Conflict(string message) => new(409, message);
}
