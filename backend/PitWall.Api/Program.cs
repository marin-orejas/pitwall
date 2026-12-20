using System.Text.Json.Serialization;
using PitWall.Api.Authentication;
using PitWall.Api.Demo;
using PitWall.Api.RateLimiting;
using PitWall.Business;
using PitWall.Data;

var builder = WebApplication.CreateBuilder(args);
var isDemo = builder.Environment.IsEnvironment("Demo");

if (isDemo)
{
    builder.Configuration.AddUserSecrets<Program>(optional: true);
    builder.Services.AddOptions<DemoOptions>()
        .BindConfiguration(DemoOptions.SectionName)
        .ValidateDataAnnotations()
        .ValidateOnStart();
    builder.Services.AddSingleton<SimulatedTimeProvider>();
    builder.Services.AddSingleton<TimeProvider>(services => services.GetRequiredService<SimulatedTimeProvider>());
}
else
{
    builder.Services.AddSingleton(TimeProvider.System);
}

builder.Services.AddPitWallData();
builder.Services.AddPitWallBusiness();
builder.Services.AddFirebaseAuthentication();
builder.Services.AddWriteRateLimit();
builder.Services.AddControllers()
    .AddJsonOptions(options => options.JsonSerializerOptions.Converters.Add(new JsonStringEnumConverter()));
builder.Services.AddProblemDetails();
builder.Services.AddOpenApi(options => options.AddDocumentTransformer<BearerSecuritySchemeTransformer>());

var app = builder.Build();

app.UseExceptionHandler();
app.UseStatusCodePages();

if (app.Environment.IsDevelopment() || isDemo)
{
    app.MapOpenApi().AllowAnonymous();
    app.UseSwaggerUI(options => options.SwaggerEndpoint("/openapi/v1.json", "PitWall API"));
}

app.UseAuthentication();
app.UseAuthorization();
app.UseRateLimiter();

app.MapControllers();
if (isDemo)
{
    app.MapDevClock();
}

app.Run();
