
async function digestMessage(message) {
  const msgUint8 = new TextEncoder().encode(message); // encode as (utf-8) Uint8Array
  const hashBuffer = await crypto.subtle.digest('SHA-1', msgUint8); // hash the message
  const hashArray = Array.from(new Uint8Array(hashBuffer)); // convert buffer to byte array
  const hashHex = hashArray
    .map((b) => b.toString(16).padStart(2, '0'))
    .join(''); // convert bytes to hex string
  return {result: hashHex};
}

window['simorgh_get_result'] = async (data) => {
  try {
    const jsonData = JSON.parse(data);
    // TextEncoder coerces non-strings instead of failing: a missing text
    // hashes the empty string, null hashes "null" and an object hashes
    // "[object Object]", all reported as a successful hash of the wrong
    // input. Reject anything that is not a string so the model can retry.
    if (typeof jsonData['text'] !== 'string') {
      throw new Error("Parameter 'text' is required and must be a string.");
    }
    return JSON.stringify(await digestMessage(jsonData['text']));
  } catch (e) {
    console.error(e);
    return JSON.stringify({error: `Failed to calculate hash: ${e.message}`});
  }
};

