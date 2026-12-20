using Microsoft.AspNetCore.Mvc;
using PitWall.Api.Contracts;
using PitWall.Business.Predictions;

namespace PitWall.Api.Controllers;

[ApiController]
[Route("api/drivers")]
public class DriversController(PredictionService predictionService) : ControllerBase
{
    [HttpGet]
    public async Task<IReadOnlyList<DriverResponse>> GetAll(CancellationToken cancellationToken)
    {
        var drivers = await predictionService.GetDriversAsync(cancellationToken);
        return drivers.Select(d => new DriverResponse(d.Id, d.GivenName, d.FamilyName)).ToList();
    }
}
