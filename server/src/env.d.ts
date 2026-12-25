interface Env {
  /** A secret of at least 32 characters. It lets a first device in, and signs what every device shows. */
  KEY: string;
  /** Only for trying out what a too old app does. */
  OLDEST?: string;
}
declare namespace Cloudflare {
  interface Env {
    KEY: string;
    OLDEST?: string;
  }
}
declare module "*.txt" {
  const text: string;
  export default text;
}
