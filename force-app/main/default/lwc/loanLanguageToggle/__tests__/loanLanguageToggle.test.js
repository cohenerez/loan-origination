import { createElement } from "lwc";
import LoanLanguageToggle, { languageKeyOf, page } from "c/loanLanguageToggle";
import setMyLanguage from "@salesforce/apex/UserLanguageController.setMyLanguage";

jest.mock(
  "@salesforce/apex/UserLanguageController.setMyLanguage",
  () => ({ default: jest.fn() }),
  { virtual: true }
);

// eslint-disable-next-line @lwc/lwc/no-async-operation
const flushPromises = () => new Promise((resolve) => setTimeout(resolve, 0));

function render() {
  const element = createElement("c-loan-language-toggle", {
    is: LoanLanguageToggle
  });
  document.body.appendChild(element);
  return element;
}

function button(element, key) {
  return element.shadowRoot.querySelector(`[data-key="${key}"]`);
}

describe("c-loan-language-toggle", () => {
  let reload;

  beforeEach(() => {
    reload = jest.spyOn(page, "reload").mockImplementation(() => {});
  });

  afterEach(() => {
    while (document.body.firstChild) {
      document.body.removeChild(document.body.firstChild);
    }
    jest.clearAllMocks();
    reload.mockRestore();
  });

  it("names both languages and marks the current one", () => {
    const element = render();

    expect(button(element, "en_US").textContent.trim()).toBe("English");
    expect(button(element, "iw").textContent.trim()).toBe("עברית");
    // Jest's @salesforce/i18n/lang is English
    expect(button(element, "en_US").getAttribute("aria-pressed")).toBe("true");
    expect(button(element, "iw").getAttribute("aria-pressed")).toBe("false");
  });

  it("switches to Hebrew and reloads the page", async () => {
    setMyLanguage.mockResolvedValue("iw");
    const element = render();

    button(element, "iw").click();
    await flushPromises();

    expect(setMyLanguage).toHaveBeenCalledWith({ languageKey: "iw" });
    expect(reload).toHaveBeenCalledTimes(1);
  });

  it("does nothing when the current language is clicked", async () => {
    const element = render();

    button(element, "en_US").click();
    await flushPromises();

    expect(setMyLanguage).not.toHaveBeenCalled();
    expect(reload).not.toHaveBeenCalled();
  });

  it("stays on the page and shows an error when the switch fails", async () => {
    setMyLanguage.mockRejectedValue({ body: { message: "No access" } });
    const element = render();
    const toast = jest.fn();
    element.addEventListener("lightning__showtoast", toast);

    button(element, "iw").click();
    await flushPromises();

    expect(reload).not.toHaveBeenCalled();
    expect(toast).toHaveBeenCalledTimes(1);
    expect(toast.mock.calls[0][0].detail.message).toBe("No access");
    expect(button(element, "iw").disabled).toBe(false);
  });

  it("reads Salesforce's two codes for Hebrew", () => {
    expect(languageKeyOf("iw")).toBe("iw");
    expect(languageKeyOf("he-IL")).toBe("iw");
    expect(languageKeyOf("en-US")).toBe("en_US");
    expect(languageKeyOf(undefined)).toBe("en_US");
  });
});
