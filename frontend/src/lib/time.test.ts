import { describe, expect, it } from "vitest";
import { addDays, campusToUtc, formatDay, timeSteps, toCampus, todayOnCampus } from "./time";

const BERLIN = "Europe/Berlin";

describe("campus time", () => {
  it.each([
    ["2027-03-02", "10:00", "2027-03-02T09:00:00.000Z"], // CET, UTC+1
    ["2027-03-27", "10:00", "2027-03-27T09:00:00.000Z"], // Saturday before the switch
    ["2027-03-28", "10:00", "2027-03-28T08:00:00.000Z"], // Sunday of the switch: already CEST
    ["2027-07-01", "07:00", "2027-07-01T05:00:00.000Z"], // summer
    ["2027-10-31", "10:00", "2027-10-31T09:00:00.000Z"], // back to CET
  ])("%s %s campus time is %s", (date, time, utc) => {
    expect(campusToUtc(date, time, BERLIN)).toBe(utc);
  });

  it("converts UTC instants back to campus date and time", () => {
    expect(toCampus("2027-03-28T08:00:00Z", BERLIN)).toEqual({ date: "2027-03-28", time: "10:00", minutes: 600 });
    // 23:30 UTC on Sunday is already Monday on campus.
    expect(toCampus("2027-03-07T23:30:00Z", BERLIN).date).toBe("2027-03-08");
  });

  it("knows today's date on campus, not in the browser's zone", () => {
    expect(todayOnCampus(BERLIN, new Date("2027-03-07T23:30:00Z"))).toBe("2027-03-08");
  });

  it("does calendar arithmetic without time zone surprises", () => {
    expect(addDays("2027-03-27", 1)).toBe("2027-03-28");
    expect(addDays("2027-03-28", 1)).toBe("2027-03-29");
    expect(addDays("2027-03-01", -1)).toBe("2027-02-28");
    expect(addDays("2027-12-27", 7)).toBe("2028-01-03");
  });

  it("works for any campus zone the backend reports", () => {
    expect(campusToUtc("2027-07-01", "09:00", "America/New_York")).toBe("2027-07-01T13:00:00.000Z");
    expect(toCampus("2027-07-01T13:00:00Z", "America/New_York").time).toBe("09:00");
  });

  it("formats days", () => {
    expect(formatDay("2027-03-02")).toBe("Tue 2 Mar");
  });

  it("lists the 15-minute booking grid", () => {
    const steps = timeSteps("07:00", "22:00", 15);
    expect(steps[0]).toBe("07:00");
    expect(steps[1]).toBe("07:15");
    expect(steps.at(-1)).toBe("22:00");
    expect(steps).toHaveLength(61);
  });
});
