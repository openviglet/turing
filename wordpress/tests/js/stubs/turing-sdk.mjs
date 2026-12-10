// The SDK names the public modules import, as no-ops: a test reaches only pure helpers.
const none = () => ( {} );
export const TURING_ANALYTICS_EVENTS = {};
export const clearTurSession = none;
export const createChatController = none;
export const createAutoComplete = none;
export const createSearchController = none;
export const createTuringAnalytics = none;
export const createTuringClient = none;
export const googleAnalyticsSink = none;
export const postClick = none;
export const recordAnswerSignal = none;
// Turing T1440: the citation numbering is a pure helper, so the tests run the SDK's own
// source (Node strips its types) instead of a copy that could drift.

export {
	citationNumbers,
	citationParts,
	citedSources,
} from '../../../../frontend/packages/sdk/src/citations.ts';
