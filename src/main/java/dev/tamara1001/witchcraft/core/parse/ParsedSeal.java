package dev.tamara1001.witchcraft.core.parse;

import java.util.List;

public class ParsedSeal {
	public RingInfo ring;

	public SymbolCandidate sigilCandidate;
	public final List<SymbolCandidate> signCandidates = new java.util.ArrayList<>();

	public List<SymbolCandidate> allCandidates() {
		var all = new java.util.ArrayList<SymbolCandidate>(signCandidates.size() + 1);
		if (sigilCandidate != null) all.add(sigilCandidate);
		all.addAll(signCandidates);
		return all;
	}
}
