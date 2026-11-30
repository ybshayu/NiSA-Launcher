package io.github.ybshayu.ns;

import android.util.Base64;

/**
 * Generates the subscription key required by
 * com.hsae.auto.IBINDER_VEHICLE -> registerVehicleCallback(cb, pkgName, key).
 *
 * Server side (AutoCore VehicleManager.parseKey) does:
 *   1. Base64Util.decode(key)          -> raw bytes
 *   2. for each byte: b ^= 119 (0x77)  -> plaintext
 *   3. new String(plaintext)           -> JSON
 *   4. reads packagename / year / month / day / data1 / data2
 *   5. rejects if pkgName mismatch (equalsIgnoreCase)
 *   6. rejects if expired: t.year > year || t.month > month || t.monthDay > day
 *      (each field compared independently, so year=2099 with month=12/day=31
 *       satisfies all three checks for any current date)
 *   7. data1 -> hashMapIF0_15, data2 -> hashMapIF16_31  (callback bitmasks)
 *
 * Bitmask map recovered from VehicleManager (data1 = IF0_15):
 *   bit0  1      onHydraulicOilDetectedResponse
 *   bit1  2      onDetectedEngineResponse
 *   bit2  4      onVDCDetectionResponse
 *   bit3  8      onEPSDetectionResponse
 *   bit4  16     onABSFaultResponse
 *   bit5  32     onLaneWarningSensorInfoResponse
 *   bit8  256    onVehicleSpeedPulseInfoResponse / onSteeringWheelAngleResponse
 *   bit9  512    onRemainingOil
 *   bit10 1024   onAverageFuelConsumptionResponse
 *   bit11 2048   onEngineRotatingSpeedResponse
 *   bit12 4096   onThrottleEffortsResponse
 *   bit13 8192   onBrakeForceResponse
 *   bit14 16384  onVehicleMileageInfoResponse
 *   bit15 32768  onTotalMileageResponse
 *
 * data2 = IF16_31:
 *   bit0  1      onTurnSignalsInfoResponse
 *   bit1  2      onIllStateResponse
 *   bit2  4      onWiperStateResponse
 *   bit3  8      onBatteryPowerResponse
 *   bit4  16     onVehicleSpeedInfoResponse
 *   bit5  32     onTpmsInfoResponse
 *   bit6  64     onSafetyBeltResponse
 *   bit8  256    onStreeringWheelReationSpeed / onIgnResponse
 *   bit9  512    onDoorResponse
 *   bit11 2048   keyLeaveCarRemind
 *
 * We request every bit (0x7FFFFFFF) so the launcher receives the full data set.
 */
public final class AuthKey {

    private static final int XOR_BYTE = 119; // 0x77

    /** Every callback bit enabled. */
    public static final int MASK_ALL = 0x7FFFFFFF;

    private AuthKey() {
    }

    /**
     * Build the key for a package.
     *
     * @param packageName must match context.getPackageName() exactly (ignoring case)
     * @param year        expiry year, use a far-future value to never expire
     * @param month       expiry month (1-12)
     * @param day         expiry day (1-31)
     * @param mask0       data1 bitmask (IF0_15)
     * @param mask1       data2 bitmask (IF16_31)
     */
    public static String build(String packageName, int year, int month, int day,
                               int mask0, int mask1) {
        String json = "{'packagename':'" + packageName
                + "','year':'" + year
                + "','month':'" + month
                + "','day':'" + day
                + "','data1':'" + mask0
                + "','data2':'" + mask1
                + "'}";
        try {
            byte[] data = json.getBytes("UTF-8");
            for (int i = 0; i < data.length; i++) {
                data[i] = (byte) (data[i] ^ XOR_BYTE);
            }
            // NO_WRAP: no trailing newline, safest for the server-side decoder
            return Base64.encodeToString(data, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    /** Non-expiring key with every callback enabled. */
    public static String buildNeverExpire(String packageName) {
        return build(packageName, 2099, 12, 31, MASK_ALL, MASK_ALL);
    }

    /** Decode a key back to JSON - used by the built-in self-test. */
    public static String decode(String key) {
        try {
            byte[] data = Base64.decode(key, Base64.DEFAULT);
            for (int i = 0; i < data.length; i++) {
                data[i] = (byte) (data[i] ^ XOR_BYTE);
            }
            return new String(data, "UTF-8");
        } catch (Exception e) {
            return "<decode failed: " + e + ">";
        }
    }
}
