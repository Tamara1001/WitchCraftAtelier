package dev.tamara1001.witchcraft.core.recognize;

public class ChamferScore {
	public float distance, score, candidateExplained, templateCovered, softDice, inkScore, contaminationRisk;
	public float unexplained() { return 1f - candidateExplained; }
}
