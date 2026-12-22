/**
 * Turns a binary {@code Response} frame into a plain object. Pure: no socket,
 * no event bus.
 * @module response-decoder
 */

import { miti99 } from '../generated/protocol.js';

const { Response } = miti99.caro.protocol;

/**
 * proto3 leaves zero values off the wire, so row 0, column 0 and empty strings
 * have to be filled back in from the schema defaults.
 */
const TO_OBJECT_OPTIONS = Object.freeze({
  defaults: true,
  arrays: true,
  enums: String,
  longs: String
});

/**
 * Decode one Response frame.
 * @param {Uint8Array} bytes
 * @returns {{ caseName: string, payload: object }|null} null when no payload is set
 * @throws {Error} when the bytes are not a valid Response
 */
export function decodeResponse(bytes) {
  const res = Response.decode(bytes);
  const caseName = res.payload; // protobufjs exposes the set oneof case name here
  if (!caseName) return null;
  const message = res[caseName];
  return { caseName, payload: message.constructor.toObject(message, TO_OBJECT_OPTIONS) };
}
