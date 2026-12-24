interface Env {
  /** A secret of at least 32 characters. It lets a first device in, and signs what every device shows. */
  KEY: string;
}
declare namespace Cloudflare {
  interface Env {
    KEY: string;
  }
}
