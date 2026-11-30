/**
 * Gives every custom label its English value in Jest. Without this, sfdx-lwc-jest replaces an
 * imported label with its name ("c.Loan_Term"), and tests could not check the text users see.
 */
const fs = require("fs");
const path = require("path");

const mockLabelsFile = path.join(
  __dirname,
  "..",
  "force-app",
  "main",
  "default",
  "labels",
  "CustomLabels.labels-meta.xml"
);

function mockDecode(text) {
  return text
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, "&");
}

const mockXml = fs.readFileSync(mockLabelsFile, "utf8");

// One label at a time; Prettier may wrap a tag as <value\n>...</value>
for (const mockLabel of mockXml.split(/<\/labels\s*>/)) {
  const mockName = /<fullName\s*>([^<]+)<\/fullName\s*>/.exec(mockLabel);
  const mockText = /<value\s*>([\s\S]*?)<\/value\s*>/.exec(mockLabel);
  if (!mockName || !mockText) {
    continue;
  }
  const mockValue = mockDecode(mockText[1]);
  // doMock, not mock: jest.mock calls are hoisted above the loop that defines them
  jest.doMock(
    `@salesforce/label/c.${mockName[1].trim()}`,
    () => ({ __esModule: true, default: mockValue }),
    { virtual: true }
  );
}
