package dev.tamara1001.witchcraft.core.compile;

public final class GlyphWarnings {
	public static final String NoRingDetected = "no_ring_detected";
	public static final String RingIncomplete = "ring_incomplete";
	public static final String UnsupportedMultipleSigils = "unsupported_multiple_sigils";
	public static final String MissingPrimarySigil = "missing_primary_sigil";
	public static final String PrimarySigilConfidenceLow = "primary_sigil_confidence_low";
	public static final String PrimarySigilAmbiguous = "primary_sigil_ambiguous";
	public static final String PrimaryElementMissing = "primary_element_missing";
	public static final String PrimaryElementUnsupported = "primary_element_unsupported";
	public static final String CenterUnknownContamination = "center_unknown_contamination";
	public static final String SymbolNearLayerBoundary = "symbol_near_layer_boundary";
	public static final String SymbolAmbiguous = "symbol_ambiguous";
	public static final String SymbolMessy = "symbol_messy";
	public static final String SymbolWrongLayer = "symbol_wrong_layer";

	public static String describe(String key) {
		switch (key) {
			case NoRingDetected: return "No se detecto el anillo.";
			case RingIncomplete: return "Anillo abierto: el hechizo queda preparado.";
			case UnsupportedMultipleSigils: return "Hay mas de un sigilo; solo se admite uno.";
			case MissingPrimarySigil: return "Falta el sigilo central.";
			case PrimarySigilConfidenceLow: return "El sigilo no se reconoce con suficiente confianza.";
			case PrimarySigilAmbiguous: return "El sigilo es ambiguo entre dos elementos.";
			case PrimaryElementMissing: return "El sigilo no define un elemento.";
			case PrimaryElementUnsupported: return "Elemento no soportado.";
			case CenterUnknownContamination: return "Hay tinta desconocida en el centro.";
			case SymbolNearLayerBoundary: return "Un simbolo esta en el borde entre capas.";
			case SymbolAmbiguous: return "Un simbolo es ambiguo.";
			case SymbolMessy: return "Un simbolo esta desprolijo.";
			case SymbolWrongLayer: return "Un simbolo esta en una capa donde no tiene efecto.";
			default: return key;
		}
	}
}
