const { jestConfig } = require("@salesforce/sfdx-lwc-jest/config");

module.exports = {
  ...jestConfig,
  modulePathIgnorePatterns: ["<rootDir>/.localdevserver"],
  // Custom labels resolve to their English values (see jest/labels.setup.js)
  setupFiles: [
    ...(jestConfig.setupFiles || []),
    "<rootDir>/jest/labels.setup.js"
  ]
};
