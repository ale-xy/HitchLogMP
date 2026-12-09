import * as logger from "firebase-functions/logger";

/**
 * publishChronicles — stage 1 skeleton (task 1.7): registered and scheduled, only logs.
 *
 * TODO(stage 2, docs/RACE_SERVICE_ARCHITECTURE.md §5.0, §5.2): find races where
 * `chroniclesPublicAt <= now` and `chroniclesPublishedAt` is not set; for every participant build
 * `races/{raceId}/publishedChronicles/{participantId}` from the live chronicle (active records
 * only, no history, no service fields), then set `chroniclesPublishedAt`. Same logic for one
 * participant backs the console's "Republish" button.
 */
export async function runPublishChronicles(scheduleTime: string | undefined): Promise<void> {
  logger.info("publishChronicles: not implemented yet (stage 2), nothing written", { scheduleTime });
}
