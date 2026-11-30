export type TurSNSiteCustomSortOrder = "ASC" | "DESC";

/** FIELD sorts by a site field; EXPRESSION holds a raw Solr sort function in `fieldName`. */
export type TurSNSiteCustomSortItemType = "FIELD" | "EXPRESSION";

export interface TurSNSiteCustomSortItem {
  id?: string;
  itemType?: TurSNSiteCustomSortItemType;
  fieldName: string;
  sortOrder: TurSNSiteCustomSortOrder;
  position: number;
}

export interface TurSNSiteCustomSort {
  id?: string;
  name: string;
  description?: string;
  items: TurSNSiteCustomSortItem[];
  /** Response only: sort expressions saved without being validated. */
  warnings?: string[];
}

export interface TurSNSiteCustomSortFieldOption {
  id: string;
  name: string;
  type?: string;
}
