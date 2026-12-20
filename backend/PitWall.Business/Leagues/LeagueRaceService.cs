using PitWall.Business.Predictions;
using PitWall.Data.Entities;
using PitWall.Data.Leagues;
using PitWall.Data.Predictions;
using PitWall.Data.Races;

namespace PitWall.Business.Leagues;

public class LeagueRaceService(
    LeagueRepository leagues,
    RaceRepository races,
    PredictionRepository predictions,
    DriverRepository drivers,
    LockPolicy lockPolicy)
{
    public async Task<GetLeagueRaceResult> GetAsync(
        int userId,
        int leagueId,
        int raceId,
        CancellationToken cancellationToken)
    {
        if (!await leagues.IsMemberAsync(leagueId, userId, cancellationToken))
        {
            return new GetLeagueRaceResult(GetLeagueRaceStatus.NotMember);
        }

        var race = await races.FindAsync(raceId, cancellationToken);
        if (race is null)
        {
            return new GetLeagueRaceResult(GetLeagueRaceStatus.RaceNotFound);
        }

        var members = await leagues.GetMemberPointsAsync(leagueId, raceId, cancellationToken);
        var entered = await predictions.GetForRaceAsync(
            raceId, members.Select(m => m.UserId).ToList(), cancellationToken);
        var isLocked = lockPolicy.IsLocked(race);
        var picks = isLocked ? await GetPicksAsync(entered, cancellationToken) : [];
        var enteredUserIds = entered.Select(p => p.UserId).ToHashSet();
        var isScored = race.HasResults && members.TrueForAll(m => m.HasScores || !enteredUserIds.Contains(m.UserId));
        var status = (isLocked, isScored) switch
        {
            (false, _) => LeagueRaceStatus.Open,
            (true, false) => LeagueRaceStatus.AwaitingResults,
            (true, true) => LeagueRaceStatus.Scored,
        };

        var listed = isScored ? members : members.OrderBy(m => m.UserId).ToList();
        return new GetLeagueRaceResult(
            GetLeagueRaceStatus.Found,
            new LeagueRace(
                race.Name,
                status,
                listed
                    .Select(member => new MemberRace(
                        member.UserId,
                        member.DisplayName,
                        IsCurrentUser: member.UserId == userId,
                        HasPrediction: enteredUserIds.Contains(member.UserId),
                        picks.GetValueOrDefault(member.UserId),
                        isScored ? member.Points : null))
                    .ToList()));
    }

    private async Task<Dictionary<int, MemberPicks>> GetPicksAsync(
        List<Prediction> entered,
        CancellationToken cancellationToken)
    {
        var picksByUser = entered.ToDictionary(p => p.UserId, PredictionPicks.From);
        var driverIds = picksByUser.Values
            .SelectMany(p => p.Podium.Append(p.PoleDriverId).Append(p.FastestLapDriverId))
            .Distinct()
            .ToList();
        var names = (await drivers.GetByIdsAsync(driverIds, cancellationToken))
            .ToDictionary(d => d.Id, DriverSummary.From);
        return picksByUser.ToDictionary(
            entry => entry.Key,
            entry => new MemberPicks(
                names[entry.Value.PoleDriverId],
                names[entry.Value.FirstDriverId],
                names[entry.Value.SecondDriverId],
                names[entry.Value.ThirdDriverId],
                names[entry.Value.FastestLapDriverId]));
    }
}
