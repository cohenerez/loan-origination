import { LightningElement } from "lwc";
import { ShowToastEvent } from "lightning/platformShowToastEvent";
import LANG from "@salesforce/i18n/lang";
import setMyLanguage from "@salesforce/apex/UserLanguageController.setMyLanguage";
import LANGUAGE from "@salesforce/label/c.Loan_LanguageSwitch";
import SWITCH_FAILED from "@salesforce/label/c.Loan_LanguageSwitchFailed";

const OPTIONS = [
  { key: "en_US", label: "English", lang: "en" },
  { key: "iw", label: "עברית", lang: "he" }
];

export function languageKeyOf(lang) {
  return /^(iw|he)\b/i.test(lang || "") ? "iw" : "en_US";
}

export const page = {
  reload() {
    window.location.reload();
  }
};

export default class LoanLanguageToggle extends LightningElement {
  labels = { language: LANGUAGE };
  current = languageKeyOf(LANG);
  busy = false;

  get options() {
    return OPTIONS.map((option) => {
      const active = option.key === this.current;
      return {
        ...option,
        pressed: String(active),
        className: active ? "option option-active" : "option"
      };
    });
  }

  async handleClick(event) {
    const languageKey = event.currentTarget.dataset.key;
    if (languageKey === this.current || this.busy) {
      return;
    }
    this.busy = true;
    try {
      await setMyLanguage({ languageKey });
      this.current = languageKey;
      page.reload();
    } catch (e) {
      this.busy = false;
      this.dispatchEvent(
        new ShowToastEvent({
          title: SWITCH_FAILED,
          message: e?.body?.message || e?.message || "",
          variant: "error"
        })
      );
    }
  }
}
