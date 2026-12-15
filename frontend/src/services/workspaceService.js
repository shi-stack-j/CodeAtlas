import { SAMPLE_ORDER_REPO } from '../data/sampleOrderManagementRepo';

/**
 * Returns the preloaded sample repository dataset.
 */
export async function getSampleWorkspace() {
  return Promise.resolve(SAMPLE_ORDER_REPO);
}
