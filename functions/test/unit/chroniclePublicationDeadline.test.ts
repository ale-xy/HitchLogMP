import { Timestamp } from "firebase-admin/firestore";
import { describe, expect, test } from "vitest";
import {
  calculatePublicationDeadline,
  resolvePublicationDeadline,
} from "../../src/chroniclePublicationDeadline";

const start = new Timestamp(1_700_000_000, 123_000_000);
const legend = { controlTimeMinutes: 200, restMinutes: 33 };
const crew = (...sexes: string[]) => ({ members: sexes.map((sex) => ({ sex })) });
const after = (minutes: number) => new Timestamp(start.seconds + minutes * 60, start.nanoseconds);

describe("calculated chronicle publication", () => {
  test("solo uses unadjusted control time plus all rest", () => {
    expect(calculatePublicationDeadline(start, "SOLO", legend, [])).toEqual(after(233));
  });

  test("only female pairs use the shorter finish window when all entered crews are female", () => {
    expect(calculatePublicationDeadline(start, "PAIR", legend, [crew("F", "F"), crew("F", "F", "F")]))
      .toEqual(after(224)); // 33 + ceil(200 × 20 / 21)
  });

  test("the longest actual pair applies to pair and team races", () => {
    const mixedAndFemale = [crew("M", "F"), crew("F", "F")];
    expect(calculatePublicationDeadline(start, "PAIR", legend, mixedAndFemale)).toEqual(after(233));
    expect(calculatePublicationDeadline(start, "TEAM", legend, [...mixedAndFemale, crew("M", "M")]))
      .toEqual(after(256)); // 33 + ceil(200 × 10 / 9)
  });

  test("no rest counts as zero, while invalid legends or incomplete pairs have no automatic deadline", () => {
    expect(calculatePublicationDeadline(start, "SOLO", { controlTimeMinutes: 200 }, [])).toEqual(after(200));
    expect(calculatePublicationDeadline(start, "SOLO", { ...legend, restMinutes: -1 }, [])).toBeNull();
    expect(calculatePublicationDeadline(start, "SOLO", { controlTimeMinutes: 0 }, [])).toBeNull();
    expect(calculatePublicationDeadline(start, "PAIR", legend, [])).toBeNull();
    expect(calculatePublicationDeadline(start, "PAIR", legend, [crew("F", "F"), crew("M")])).toBeNull();
    expect(calculatePublicationDeadline(start, "PAIR", legend, [crew("F", "X")])).toBeNull();
    expect(calculatePublicationDeadline(undefined, "PAIR", legend, [crew("F", "F")])).toBeNull();
  });

  test("explicit time can delay the calculation, including when a date cannot be calculated", () => {
    expect(resolvePublicationDeadline(after(10), after(30))).toEqual(after(30));
    expect(resolvePublicationDeadline(after(30), after(10))).toEqual(after(30));
    expect(resolvePublicationDeadline(null, after(30))).toEqual(after(30));
    expect(resolvePublicationDeadline(after(30), undefined)).toEqual(after(30));
    expect(resolvePublicationDeadline(after(30), "malformed")).toBeNull();
  });
});
