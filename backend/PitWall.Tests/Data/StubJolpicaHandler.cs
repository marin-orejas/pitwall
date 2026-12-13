using System.Net;
using System.Text;

namespace PitWall.Tests.Data;

public sealed class StubJolpicaHandler : HttpMessageHandler
{
    private readonly Dictionary<string, (HttpStatusCode Status, string Body)> responses = new(StringComparer.Ordinal);

    public List<Uri> Requests { get; } = [];

    public StubJolpicaHandler Respond(string path, HttpStatusCode status, string body)
    {
        responses[path] = (status, body);
        return this;
    }

    public StubJolpicaHandler Respond(string path, string body) => Respond(path, HttpStatusCode.OK, body);

    protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken cancellationToken)
    {
        var uri = request.RequestUri!;
        Requests.Add(uri);

        var (status, body) = responses.TryGetValue(uri.AbsolutePath, out var response)
            ? response
            : (HttpStatusCode.NotFound, "{}");

        return Task.FromResult(new HttpResponseMessage(status)
        {
            Content = new StringContent(body, Encoding.UTF8, "application/json"),
            RequestMessage = request,
        });
    }
}
