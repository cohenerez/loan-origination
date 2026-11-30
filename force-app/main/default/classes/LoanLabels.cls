/**
 * Text shown to users, in the running user's language. Picklist values use the field's translated
 * labels (Translation Workbench), everything else comes from custom labels (System.Label.Loan_*).
 */
public with sharing class LoanLabels {
  private static final Map<SObjectField, Map<String, String>> PICKLIST_LABELS = new Map<SObjectField, Map<String, String>>();

  /**
   * Fills {0}, {1}... in a label. Unlike String.format it leaves apostrophes alone,
   * so labels such as "can't" need no MessageFormat escaping.
   */
  public static String format(String template, List<Object> args) {
    String text = template;
    for (Integer i = 0; i < args.size(); i++) {
      Object arg = args[i];
      text = text.replace(
        '{' + i + '}',
        arg == null ? '' : String.valueOf(arg)
      );
    }
    return text;
  }

  public static String format(String template, Object arg) {
    return format(template, new List<Object>{ arg });
  }

  /** The translated label of a picklist value, or the API name with spaces if the value is unknown. */
  public static String picklistLabel(SObjectField field, String apiValue) {
    if (apiValue == null) {
      return null;
    }
    if (!PICKLIST_LABELS.containsKey(field)) {
      Map<String, String> labels = new Map<String, String>();
      for (
        Schema.PicklistEntry entry : field.getDescribe().getPicklistValues()
      ) {
        labels.put(entry.getValue(), entry.getLabel());
      }
      PICKLIST_LABELS.put(field, labels);
    }
    String label = PICKLIST_LABELS.get(field).get(apiValue);
    return label != null ? label : apiValue.replace('_', ' ');
  }

  public static String status(String apiValue) {
    return picklistLabel(Loan_Application__c.Status__c, apiValue);
  }

  public static String approvalLevel(String apiValue) {
    return picklistLabel(Loan_Application__c.Approval_Level__c, apiValue);
  }

  public static String purpose(String apiValue) {
    return picklistLabel(Loan_Application__c.Purpose__c, apiValue);
  }

  public static String checkStatus(String apiValue) {
    return picklistLabel(Credit_Check__c.Status__c, apiValue);
  }
}
