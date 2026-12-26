import type { Feature, FileContent } from "write-excel-file/universal-single-thread";
import { alertsSheet } from "./alertsSheet";
import { daysSheet } from "./daysSheet";
import type { History } from "./sheet";
import { summarySheet } from "./summarySheet";
import { tripsSheet } from "./tripsSheet";

export type { History, VehicleHistory } from "./sheet";

export const historySheets = (history: History) => [
  summarySheet(history),
  ...(history.hasTrips ? [tripsSheet(history)] : []),
  daysSheet(history),
  alertsSheet(history),
];

/** The library has no option to print all the columns on one page. */
const fitToPage: Feature<FileContent | string> = {
  files: {
    transform: {
      "xl/worksheets/sheet{id}.xml": {
        transform: (xml) =>
          xml.replace(/<worksheet[^>]*>/, '$&<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>').replace("<pageSetup ", '<pageSetup fitToHeight="0" '),
      },
    },
  },
};

export async function historyFile(history: History): Promise<Blob> {
  // The version without workers: the security policy of the server blocks the workers of this library.
  const { default: writeExcelFile } = await import("write-excel-file/universal-single-thread");
  return writeExcelFile(historySheets(history), { fontFamily: "Calibri", fontSize: 11, features: [fitToPage] }).toBlob();
}
