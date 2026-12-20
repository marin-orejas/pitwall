using Microsoft.EntityFrameworkCore.Migrations;
using Npgsql.EntityFrameworkCore.PostgreSQL.Metadata;

#nullable disable

namespace PitWall.Data.Migrations
{
    /// <inheritdoc />
    public partial class AddPredictions : Migration
    {
        /// <inheritdoc />
        protected override void Up(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.CreateTable(
                name: "Predictions",
                columns: table => new
                {
                    Id = table.Column<int>(type: "integer", nullable: false)
                        .Annotation("Npgsql:ValueGenerationStrategy", NpgsqlValueGenerationStrategy.IdentityByDefaultColumn),
                    UserId = table.Column<int>(type: "integer", nullable: false),
                    RaceId = table.Column<int>(type: "integer", nullable: false),
                    PoleDriverId = table.Column<int>(type: "integer", nullable: false),
                    FirstDriverId = table.Column<int>(type: "integer", nullable: false),
                    SecondDriverId = table.Column<int>(type: "integer", nullable: false),
                    ThirdDriverId = table.Column<int>(type: "integer", nullable: false),
                    FastestLapDriverId = table.Column<int>(type: "integer", nullable: false)
                },
                constraints: table =>
                {
                    table.PrimaryKey("PK_Predictions", x => x.Id);
                    table.ForeignKey(
                        name: "FK_Predictions_Drivers_FastestLapDriverId",
                        column: x => x.FastestLapDriverId,
                        principalTable: "Drivers",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_Predictions_Drivers_FirstDriverId",
                        column: x => x.FirstDriverId,
                        principalTable: "Drivers",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_Predictions_Drivers_PoleDriverId",
                        column: x => x.PoleDriverId,
                        principalTable: "Drivers",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_Predictions_Drivers_SecondDriverId",
                        column: x => x.SecondDriverId,
                        principalTable: "Drivers",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_Predictions_Drivers_ThirdDriverId",
                        column: x => x.ThirdDriverId,
                        principalTable: "Drivers",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_Predictions_Races_RaceId",
                        column: x => x.RaceId,
                        principalTable: "Races",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Restrict);
                    table.ForeignKey(
                        name: "FK_Predictions_Users_UserId",
                        column: x => x.UserId,
                        principalTable: "Users",
                        principalColumn: "Id",
                        onDelete: ReferentialAction.Cascade);
                });

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_FastestLapDriverId",
                table: "Predictions",
                column: "FastestLapDriverId");

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_FirstDriverId",
                table: "Predictions",
                column: "FirstDriverId");

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_PoleDriverId",
                table: "Predictions",
                column: "PoleDriverId");

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_RaceId",
                table: "Predictions",
                column: "RaceId");

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_SecondDriverId",
                table: "Predictions",
                column: "SecondDriverId");

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_ThirdDriverId",
                table: "Predictions",
                column: "ThirdDriverId");

            migrationBuilder.CreateIndex(
                name: "IX_Predictions_UserId_RaceId",
                table: "Predictions",
                columns: new[] { "UserId", "RaceId" },
                unique: true);
        }

        /// <inheritdoc />
        protected override void Down(MigrationBuilder migrationBuilder)
        {
            migrationBuilder.DropTable(
                name: "Predictions");
        }
    }
}
