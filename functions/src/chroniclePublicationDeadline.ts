import { Timestamp } from "firebase-admin/firestore";

const MAX_LEGEND_MINUTES = 2_147_483_647; // Kotlin Int in the persisted legend
const MAX_TIMESTAMP_SECONDS = Date.UTC(10_000, 0, 1) / 1000;

function isLegendMinutes(value: unknown): value is number {
  return typeof value === "number" && Number.isInteger(value) && value >= 0 && value <= MAX_LEGEND_MINUTES;
}

function pairMovingMinutes(crew: unknown, controlMinutes: number): number | null {
  if (typeof crew !== "object" || crew === null || !("members" in crew) ||
      !Array.isArray(crew.members) || crew.members.length < 2) return null;
  const sexes = crew.members.map((member: unknown) => (
    typeof member === "object" && member !== null && "sex" in member ? member.sex : null
  ));
  if (sexes.some((sex) => sex !== "M" && sex !== "F")) return null;
  if (sexes.every((sex) => sex === "M")) return Math.ceil(controlMinutes * 10 / 9);
  if (sexes.every((sex) => sex === "F")) return Math.ceil(controlMinutes * 20 / 21);
  return controlMinutes;
}

/** Last permissible finish for the actual roster. Missing values yield no automatic deadline. */
export function calculatePublicationDeadline(
  start: unknown,
  kind: unknown,
  legend: unknown,
  crews: readonly unknown[],
): Timestamp | null {
  if (!(start instanceof Timestamp) || typeof legend !== "object" || legend === null ||
      !("controlTimeMinutes" in legend) || !isLegendMinutes(legend.controlTimeMinutes) ||
      legend.controlTimeMinutes === 0) return null;
  const restMinutes = "restMinutes" in legend ? legend.restMinutes ?? 0 : 0;
  if (!isLegendMinutes(restMinutes)) return null;

  const controlMinutes = legend.controlTimeMinutes;
  let movingMinutes = controlMinutes;
  if (kind === "PAIR" || kind === "TEAM") {
    if (crews.length === 0) return null;
    movingMinutes = 0;
    for (const crew of crews) {
      const limit = pairMovingMinutes(crew, controlMinutes);
      if (limit === null) return null;
      movingMinutes = Math.max(movingMinutes, limit);
    }
  } else if (kind !== "SOLO") {
    return null;
  }

  const endSeconds = start.seconds + (restMinutes + movingMinutes) * 60;
  return endSeconds < MAX_TIMESTAMP_SECONDS ? new Timestamp(endSeconds, start.nanoseconds) : null;
}

/** A trusted explicit time may postpone, but cannot advance, a calculated deadline. */
export function resolvePublicationDeadline(
  calculated: Timestamp | null,
  explicit: unknown,
): Timestamp | null {
  if (explicit == null) return calculated;
  if (!(explicit instanceof Timestamp)) return null;
  return calculated !== null && calculated.toMillis() > explicit.toMillis() ? calculated : explicit;
}
