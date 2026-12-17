package ir.amirhesambandegan.voidray.data.local.database

import androidx.room3.ColumnTypeConverter
import ir.amirhesambandegan.voidray.domain.model.ProxyProtocol
import ir.amirhesambandegan.voidray.domain.model.VpnEngineType

object VoidRayTypeConverters {

    @ColumnTypeConverter
    fun fromEngineType(value: VpnEngineType): String = value.name

    @ColumnTypeConverter
    fun toEngineType(value: String): VpnEngineType {
        return runCatching { VpnEngineType.valueOf(value) }.getOrDefault(VpnEngineType.SING_BOX)
    }

    @ColumnTypeConverter
    fun fromProxyProtocol(value: ProxyProtocol): String = value.name

    @ColumnTypeConverter
    fun toProxyProtocol(value: String): ProxyProtocol {
        return runCatching { ProxyProtocol.valueOf(value) }.getOrDefault(ProxyProtocol.UNKNOWN)
    }
}
