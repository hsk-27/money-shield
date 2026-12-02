package com.monerosheild.algorithm;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Directed Graph Engine with Cycle Detection (3-Color DFS Algorithm).
 * Detects Money Mule circular layering rings (A -> B -> C -> A) in O(V + E) time.
 */
public class MoneyMuleGraphDetector {

    public static class CycleResult {
        private final boolean cycleDetected;
        private final List<String> cyclePath;

        public CycleResult(boolean cycleDetected, List<String> cyclePath) {
            this.cycleDetected = cycleDetected;
            this.cyclePath = cyclePath;
        }

        public boolean isCycleDetected() { return cycleDetected; }
        public List<String> getCyclePath() { return cyclePath; }
        public String getFormattedPath() {
            return String.join(" -> ", cyclePath);
        }
    }

    private enum Color {
        WHITE, // Unvisited
        GRAY,  // Currently active in recursion call stack
        BLACK  // Fully processed
    }

    // Adjacency List: Account -> Set of Recipient Accounts
    private final Map<String, Set<String>> adjacencyList = new ConcurrentHashMap<>();

    public synchronized void addEdge(String from, String to) {
        adjacencyList.computeIfAbsent(from, k -> ConcurrentHashMap.newKeySet()).add(to);
        // Ensure destination node exists in graph keys
        adjacencyList.putIfAbsent(to, ConcurrentHashMap.newKeySet());
    }

    /**
     * Checks if adding a directed edge (from -> to) would complete a circular money laundering ring.
     * Uses Depth First Search (DFS) with 3-color graph coloring.
     */
    public synchronized CycleResult checkHypotheticalCycle(String from, String to) {
        // Direct self-loop check
        if (from.equalsIgnoreCase(to)) {
            return new CycleResult(true, List.of(from, to));
        }

        // Temporarily add edge to test
        Set<String> fromNeighbors = adjacencyList.computeIfAbsent(from, k -> ConcurrentHashMap.newKeySet());
        boolean wasNewEdge = fromNeighbors.add(to);
        adjacencyList.putIfAbsent(to, ConcurrentHashMap.newKeySet());

        // Run 3-color DFS
        Map<String, Color> colors = new HashMap<>();
        Map<String, String> parentMap = new HashMap<>();
        for (String node : adjacencyList.keySet()) {
            colors.put(node, Color.WHITE);
        }

        List<String> cyclePath = new ArrayList<>();
        boolean hasCycle = dfsVisit(from, colors, parentMap, cyclePath);

        // Revert hypothetical edge if it wasn't there originally
        if (wasNewEdge) {
            fromNeighbors.remove(to);
        }

        return new CycleResult(hasCycle, cyclePath);
    }

    private boolean dfsVisit(String current, Map<String, Color> colors,
                             Map<String, String> parentMap, List<String> cyclePath) {
        colors.put(current, Color.GRAY);

        Set<String> neighbors = adjacencyList.getOrDefault(current, Collections.emptySet());
        for (String neighbor : neighbors) {
            Color neighborColor = colors.getOrDefault(neighbor, Color.WHITE);

            if (neighborColor == Color.GRAY) {
                // Detected Back-Edge! Cycle found!
                reconstructCycle(current, neighbor, parentMap, cyclePath);
                return true;
            }

            if (neighborColor == Color.WHITE) {
                parentMap.put(neighbor, current);
                if (dfsVisit(neighbor, colors, parentMap, cyclePath)) {
                    return true;
                }
            }
        }

        colors.put(current, Color.BLACK);
        return false;
    }

    private void reconstructCycle(String end, String start, Map<String, String> parentMap, List<String> cyclePath) {
        cyclePath.clear();
        cyclePath.add(start);
        String curr = end;
        while (curr != null && !curr.equals(start)) {
            cyclePath.add(curr);
            curr = parentMap.get(curr);
        }
        cyclePath.add(start);
        Collections.reverse(cyclePath);
    }

    public synchronized Map<String, Set<String>> getSnapshot() {
        Map<String, Set<String>> copy = new HashMap<>();
        for (Map.Entry<String, Set<String>> entry : adjacencyList.entrySet()) {
            copy.put(entry.getKey(), new HashSet<>(entry.getValue()));
        }
        return copy;
    }

    public synchronized void reset() {
        adjacencyList.clear();
    }
}
