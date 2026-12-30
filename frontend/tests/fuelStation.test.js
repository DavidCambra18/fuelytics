import test from "node:test";
import assert from "node:assert/strict";
import { stationAddress, stationAfterFuelChange, stationInput } from "../src/utils/fuelStation.js";

const station = { id: 32, name: "Repsol", brand: "Repsol", address: "Calle Mayor", municipality: "León" };

test("al seleccionar una estación solo se envía la referencia al catálogo", () => {
  assert.deepEqual(stationInput(station), { id: 32 });
  assert.equal(stationAddress(station), "Calle Mayor · León");
  assert.equal(stationInput(null), null);
});

test("el nombre privado manual se distingue de la marca", () => {
  assert.deepEqual(stationInput({ name: "  Garaje de casa  " }), { name: "Garaje de casa", brand: null });
  assert.deepEqual(stationInput({ name: "Mi parada", brand: "BP" }), { name: "Mi parada", brand: "BP" });
});

test("un híbrido solo conserva la estación al cambiar entre combustibles", () => {
  assert.equal(stationAfterFuelChange(station, "diesel", "diesel_premium"), station);
  assert.equal(stationAfterFuelChange(station, "diesel", "electricity"), null);
  assert.equal(stationAfterFuelChange({ name: "Casa" }, "electricity", "gasoline_95"), null);
});
