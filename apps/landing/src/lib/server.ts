// One CMS client per server process, so the in-memory cache is shared by all visits.
import { createCmsClient, cmsConfigFromEnv, type CmsClient } from "./cms";

let client: CmsClient | undefined;

export function getCms(): CmsClient {
  client ??= createCmsClient(cmsConfigFromEnv());
  return client;
}
