import importlib.util
import io
import random
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch


spec = importlib.util.spec_from_file_location("mixed_load", Path(__file__).with_name("mixed-load.py"))
mixed_load = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mixed_load)


class ImmediateExecutor:
    def __init__(self, max_workers):
        pass

    def __enter__(self):
        return self

    def __exit__(self, *_):
        pass

    def submit(self, run, *args):
        result = run(*args)
        return SimpleNamespace(result=lambda: result)


class ArrivalReplayTest(unittest.TestCase):
    def test_trace_preserves_routes_counts_and_idle_seconds(self):
        trace = mixed_load.read_trace(io.StringIO(
            "second,method,route,count\n"
            "105,GET,/,1\n"
            "102,POST,/api/ai/chat,1\n"
            "105,GET,/,2\n"
            "105,GET,/api/sync/list,1\n"
        ))
        arrivals = list(mixed_load.trace_arrivals(trace, random.Random(43923)))
        self.assertEqual(arrivals[0], ("chat", 0, 1.0, None, None))
        self.assertCountEqual([entry[0] for entry in arrivals[1:]], ["home", "home", "home", "sync"])
        self.assertEqual([entry[1] for entry in arrivals[1:]], [3.0, 3.25, 3.5, 3.75])

    def test_repeated_wallet_retains_its_identity_with_different_upstream_delays(self):
        trace = mixed_load.read_trace(io.StringIO(
            "second,method,route,count,wallet,upstream_ms\n"
            "102,POST,/api/ai/chat,1,hot,200\n"
            "102,POST,/api/ai/chat,2,hot,600\n"
            "103,POST,/api/ai/chat,1,other,1000\n"
        ))
        arrivals = list(mixed_load.trace_arrivals(trace, random.Random(43923)))
        self.assertCountEqual([entry[3:] for entry in arrivals[:3]], [(0, 200), (0, 600), (0, 600)])
        self.assertEqual(arrivals[3], ("chat", 1, 1.0, 1, 1000))

    def test_ai_profile_on_non_ai_route_is_rejected(self):
        trace = io.StringIO("second,method,route,count,wallet,upstream_ms\n100,GET,/,1,,900\n")
        with self.assertRaisesRegex(ValueError, "only supported for chat.*line 2"):
            mixed_load.read_trace(trace)

    def test_mock_applies_the_duration_sent_for_that_request(self):
        raw = b'{"input":[{"role":"user","content":"Hi lyixi-mock-42-delay-ms=825"}]}'
        handler = mixed_load.Provider.__new__(mixed_load.Provider)
        handler.path = "/v1/responses"
        handler.headers = {"Content-Length": str(len(raw))}
        handler.rfile = io.BytesIO(raw)
        handler.wfile = io.BytesIO()
        handler.send_response = lambda *_: None
        handler.send_header = lambda *_: None
        handler.end_headers = lambda: None
        with patch.object(mixed_load.time, "sleep") as sleep, \
                patch.object(mixed_load.Provider, "calls", 0), \
                patch.object(mixed_load.Provider, "profiled_calls", 0), \
                patch.object(mixed_load.Provider, "timings", {}):
            handler.do_POST()
            sleep.assert_called_once_with(0.825)
            self.assertEqual(mixed_load.Provider.profiled_calls, 1)
            self.assertIn(42, mixed_load.Provider.timings)
        self.assertEqual(handler.wfile.getvalue(), mixed_load.PROVIDER_BODY)

    def test_unsupported_route_is_not_dropped(self):
        trace = io.StringIO("second,method,route,count\n100,GET,/news,20\n")
        with self.assertRaisesRegex(ValueError, "no fixture.*line 2"):
            mixed_load.read_trace(trace)

    def test_missed_arrivals_are_not_replayed_late(self):
        now = 0.0
        stalled = False
        issued = []

        def sleep(delay):
            nonlocal now, stalled
            now += delay
            if not stalled:
                stalled = True
                now += 0.35

        load = SimpleNamespace(
            fixture={"tokens": ["fixture"]},
            request=lambda route, index, user, upstream_ms: issued.append(index),
        )
        with patch.object(mixed_load.time, "monotonic", lambda: now), \
                patch.object(mixed_load.time, "sleep", sleep), \
                patch.object(mixed_load, "cpu", lambda pid: 0), \
                patch.object(mixed_load.concurrent.futures, "ThreadPoolExecutor", ImmediateExecutor):
            result = mixed_load.window(load, 1, [1, 2], 0,
                                       lambda rng: mixed_load.fixed_arrivals(10, 1, rng))
        self.assertEqual(issued, [0, 4, 5, 6, 7, 8, 9])
        self.assertEqual(result["offeredRequests"], 10)
        self.assertEqual(result["schedulerMisses"], 3)
        self.assertEqual(result["completedInWindow"], 7)


if __name__ == "__main__":
    unittest.main()
