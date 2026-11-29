import { crc32 } from "node:zlib";

function protobuf(bytes, start, end) {
  const fields = [];
  let offset = start;
  function varint() {
    let value = 0n;
    for (let shift = 0n; shift <= 63n && offset < end; shift += 7n) {
      const byte = bytes[offset++];
      value |= BigInt(byte & 127) << shift;
      if (byte < 128) return value;
    }
    throw new Error("无效的 protobuf 整数");
  }
  while (offset < end) {
    const tag = Number(varint());
    const id = tag >>> 3;
    const wire = tag & 7;
    if (!id || tag > 0xffffffff) throw new Error("无效的 protobuf 标记");
    if (wire === 0) {
      fields.push({ id, wire, value: varint() });
      continue;
    }
    const length = wire === 2 ? Number(varint()) : wire === 1 ? 8 : wire === 5 ? 4 : NaN;
    const next = offset + length;
    if (!Number.isSafeInteger(next) || next > end) throw new Error("无效的 protobuf 数据区间");
    fields.push({ id, wire, start: offset, end: next });
    offset = next;
  }
  return fields;
}

function onnxData(bytes) {
  // ModelProto.graph → GraphProto.initializer → 非字符串 TensorProto.raw_data。
  const graphs = protobuf(bytes, 0, bytes.length).filter(field => field.id === 7 && field.wire === 2);
  if (graphs.length !== 1) return [];
  const [graph] = graphs;
  const ranges = [];
  for (const initializer of protobuf(bytes, graph.start, graph.end)) {
    if (initializer.id !== 5 || initializer.wire !== 2) continue;
    const fields = protobuf(bytes, initializer.start, initializer.end);
    const types = fields.filter(field => field.id === 2 && field.wire === 0);
    if (types.length !== 1 || types[0].value === 0n || types[0].value === 8n || types[0].value > 26n) continue;
    const data = fields.filter(field => field.id === 9 && field.wire === 2);
    if (data.length === 1) ranges.push(data[0]);
  }
  return ranges;
}

function pngData(bytes) {
  const signature = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
  if (!bytes.subarray(0, 8).equals(signature)) return [];
  const ranges = [];
  for (let offset = 8; offset + 12 <= bytes.length;) {
    const length = bytes.readUInt32BE(offset);
    const start = offset + 8;
    const end = start + length;
    if (end + 4 > bytes.length || crc32(bytes.subarray(offset + 4, end)) !== bytes.readUInt32BE(end)) return [];
    const chunk = bytes.toString("ascii", offset + 4, start);
    if (offset === 8 && (chunk !== "IHDR" || length !== 13)) return [];
    if (chunk === "IDAT") ranges.push({ start, end });
    if (chunk === "IEND") return length === 0 && end + 4 === bytes.length ? ranges : [];
    offset = end + 4;
  }
  return [];
}

export function binaryProofVerifier() {
  const cache = new WeakMap();
  return (kind, body, line, value, evidence) => {
    if (!cache.has(body)) cache.set(body, new Map());
    const byKind = cache.get(body);
    if (!byKind.has(kind)) {
      try {
        byKind.set(kind, kind === "onnx-raw-data" ? onnxData(body) : pngData(body));
      } catch {
        return false;
      }
    }
    const regions = byKind.get(kind);
    const needle = Buffer.from(value, "utf8");
    let start = 0;
    for (let row = 1; row < line; row += 1) {
      start = body.indexOf(10, start) + 1;
      if (!start) return false;
    }
    const newline = body.indexOf(10, start);
    const end = newline === -1 ? body.length : newline;
    let matched = 0;
    for (let offset = body.indexOf(needle, start); offset !== -1 && offset + needle.length <= end;
      offset = body.indexOf(needle, offset + needle.length)) {
      const span = evidence[matched++];
      if (!span || span[0] !== offset || span[1] !== needle.length ||
          !regions.some(range => range.start === span[2] && range.end === span[3])) return false;
    }
    return matched === evidence.length;
  };
}
