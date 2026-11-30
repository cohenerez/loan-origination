import { format } from "c/loanI18n";

describe("c-loan-i18n format", () => {
  it("fills numbered placeholders in any order", () => {
    expect(format("{0} is now {1}.", "LA-000012", "Approved")).toBe(
      "LA-000012 is now Approved."
    );
    expect(format("לא ניתן לשנות מ-{1} ל-{0}", "אושרה", "טיוטה")).toBe(
      "לא ניתן לשנות מ-טיוטה ל-אושרה"
    );
  });

  it("repeats a placeholder and leaves apostrophes alone", () => {
    expect(format("{0} can't be {0}", "x")).toBe("x can't be x");
  });

  it("writes nothing for missing values", () => {
    expect(format("Score {0}{1}", 750)).toBe("Score 750");
    expect(format("Score {0}", null)).toBe("Score ");
  });
});
