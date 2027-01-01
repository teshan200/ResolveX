import type { EvidenceFile, TicketEvidence } from '@/types/ticket';

/** Data-access contract for the photos and PDFs of a ticket. */
export type EvidenceRepository = {
  /**
   * Uploads one evidence file and scans it for malware. `onProgress` receives the fraction
   * uploaded (0 to 1). Resolving means the file was uploaded and scanned clean; a rejection means
   * it was not accepted.
   */
  uploadEvidenceFile(
    id: string,
    file: EvidenceFile,
    onProgress: (fraction: number) => void,
  ): Promise<void>;
  /**
   * Attaches already uploaded files and a caption to the ticket. A rejection means nothing was
   * attached.
   */
  attachEvidence(id: string, evidence: TicketEvidence): Promise<void>;
};

const UPLOAD_STEPS = 5;
const UPLOAD_STEP_MS = 300;

/**
 * Stand-in that keeps nothing: there is no evidence API yet. Until there is one, no screen may
 * lead to "Add evidence", or staff would think their files were saved.
 */
export const evidenceRepository: EvidenceRepository = {
  async uploadEvidenceFile(_id, _file, onProgress) {
    for (let step = 1; step <= UPLOAD_STEPS; step += 1) {
      await new Promise((resolve) => setTimeout(resolve, UPLOAD_STEP_MS));
      onProgress(step / UPLOAD_STEPS);
    }
  },
  async attachEvidence() {},
};
