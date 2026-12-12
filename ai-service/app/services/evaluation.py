"""RAG retrieval metrics (section 8.6): Precision@K, Recall@K and MRR over a labelled question set."""


def evaluate(queries: list[dict], k: int) -> dict:
    k = max(1, k)
    per_query = []
    precisions, recalls, reciprocal_ranks = [], [], []
    unsupported = 0
    for q in queries:
        expected = set(q["expected"])
        retrieved = list(dict.fromkeys(q["retrieved"]))[:k]
        hits = [doc for doc in retrieved if doc in expected]
        precision = len(hits) / k
        recall = len(hits) / len(expected) if expected else 0.0
        rank = next((i + 1 for i, doc in enumerate(retrieved) if doc in expected), None)
        rr = 1.0 / rank if rank else 0.0
        if not hits:
            unsupported += 1
        precisions.append(precision)
        recalls.append(recall)
        reciprocal_ranks.append(rr)
        per_query.append({"question": q["question"], "precisionAtK": round(precision, 4),
                          "recallAtK": round(recall, 4), "reciprocalRank": round(rr, 4), "firstRelevantRank": rank})
    n = len(queries) or 1
    return {
        "k": k,
        "queries": len(queries),
        "precisionAtK": round(sum(precisions) / n, 4),
        "recallAtK": round(sum(recalls) / n, 4),
        "mrr": round(sum(reciprocal_ranks) / n, 4),
        "noRelevantResultRate": round(unsupported / n, 4),
        "perQuery": per_query,
    }
