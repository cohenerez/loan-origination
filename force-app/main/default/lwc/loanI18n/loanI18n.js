/**
 * Fills {0}, {1}... in a custom label: format("{0} is now {1}.", "LA-000012", "Approved").
 * Labels come from @salesforce/label imports, so they follow the user's language.
 */
export function format(template, ...args) {
  return String(template).replace(/\{(\d+)\}/g, (match, index) => {
    const value = args[Number(index)];
    return value === undefined || value === null ? "" : String(value);
  });
}
