export type TurSNSiteSearchRuleParameter = "QUERY" | "FILTER_QUERY" | "SORT" | "LOCALE";
export type TurSNSiteSearchRuleOperator = "EQUALS" | "CONTAINS" | "STARTS_WITH" | "MATCHES_ANY" | "IS_EMPTY";
export type TurSNSiteSearchRuleActionType = "SET_SORT" | "ADD_FACETS" | "REMOVE_FACETS" | "SET_ROWS" | "ADD_FILTER_QUERY" | "SET_BOOST_QUERY" | "SET_PROFILE";
export type TurSNSiteSearchRuleLogicOperator = "AND" | "OR";

export interface TurSNSiteSearchRuleCondition {
  id?: string;
  parameter: TurSNSiteSearchRuleParameter;
  operator: TurSNSiteSearchRuleOperator;
  fieldName?: string;
  value?: string;
  logicOperator: TurSNSiteSearchRuleLogicOperator;
}

export interface TurSNSiteSearchRuleAction {
  id?: string;
  actionType: TurSNSiteSearchRuleActionType;
  value: string;
}

export interface TurSNSiteSearchRule {
  id?: string;
  name: string;
  description?: string;
  position: number;
  enabled: boolean;
  conditions: TurSNSiteSearchRuleCondition[];
  actions: TurSNSiteSearchRuleAction[];
  /** Response only: boost queries saved without being validated (and why). */
  warnings?: string[];
}

export interface TurSNSiteSearchRuleFieldOption {
  id: string;
  name: string;
  type?: string;
  facet?: boolean;
  facetName?: string;
}

/** Result of checking a boost query against the site's search engine. */
export interface TurSNSiteBoostQueryValidation {
  status: "VALID" | "INVALID" | "UNAVAILABLE" | "UNSUPPORTED";
  message: string | null;
}
