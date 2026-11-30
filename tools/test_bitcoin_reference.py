import unittest

from tools.bitcoin_miner_adapter import scan_and_verify

from tools.bitcoin_reference import (
    BitcoinHeader,
    attacker_success_probability,
    block_work,
    compact_to_target,
    required_confirmations,
    verify_header_chain,
    verify_header_pow,
    verify_merkle_branch,
    verify_spv_inclusion,
)

# Bitcoin mainnet genesis header, serialized in its canonical 80-byte form.
GENESIS_HEADER = bytes.fromhex(
    "01000000"
    + "00" * 32
    + "3ba3edfd7a7b12b27ac72c3e67768f617fc81bc3888a51323a9fb8aa4b1e5e4a"
    + "29ab5f49"
    + "ffff001d"
    + "1dac2b7c"
)


class BitcoinReferenceTests(unittest.TestCase):
    def test_genesis_header_is_exactly_80_bytes_and_pow_valid(self):
        self.assertEqual(len(GENESIS_HEADER), 80)
        header = BitcoinHeader.parse(GENESIS_HEADER)
        self.assertEqual(header.digest[::-1].hex(),
                         "000000000019d6689c085ae165831e934ff763ae46a2a6c172b3f1b60a8ce26f")
        self.assertTrue(verify_header_pow(header))

    def test_compact_target_and_chainwork(self):
        target = compact_to_target(0x1D00FFFF)
        self.assertGreater(target, 0)
        self.assertEqual(block_work(target), (1 << 256) // (target + 1))

    def test_invalid_compact_targets_rejected(self):
        for bits in (0, 0x1D80FFFF, 0x23000001):
            with self.subTest(bits=bits):
                with self.assertRaises(ValueError):
                    compact_to_target(bits)

    def test_merkle_branch_and_tamper_rejection(self):
        left = bytes.fromhex("11" * 32)
        right = bytes.fromhex("22" * 32)
        from tools.bitcoin_reference import sha256d
        root = sha256d(left + right)
        self.assertTrue(verify_merkle_branch(left, [(right, False)], root))
        self.assertFalse(verify_merkle_branch(left, [(right, True)], root))

    def test_spv_inclusion_on_genesis_header(self):
        header = BitcoinHeader.parse(GENESIS_HEADER)
        self.assertTrue(verify_spv_inclusion(
            [header], 0, header.merkle_root, [], min_confirmations=1
        ))
        self.assertFalse(verify_spv_inclusion(
            [header], 0, header.merkle_root, [], min_confirmations=2
        ))

    def test_adapter_cross_checks_cryptic_scanner_against_bitcoin_reference(self):
        nonce = 0x1DAC2B7C
        receipt = scan_and_verify(
            GENESIS_HEADER,
            start_nonce=nonce,
            stop_nonce=nonce + 1,
            workers=1,
            chunk_size=1,
        )
        self.assertEqual(receipt["profile_id"], "sha256d-80-v1")
        self.assertEqual(receipt["attempts"], 1)
        self.assertEqual(receipt["candidate_count"], 1)
        self.assertTrue(receipt["all_candidates_verified"])
        self.assertTrue(receipt["candidate_checks"][0]["cryptic_verifier"])
        self.assertTrue(receipt["candidate_checks"][0]["bitcoin_reference_verifier"])

    def test_header_chain_work_report(self):
        report = verify_header_chain([GENESIS_HEADER])
        self.assertTrue(report.valid)
        self.assertEqual(report.headers_checked, 1)
        self.assertGreater(report.cumulative_work, 0)

    def test_nakamoto_probability_reference_values(self):
        self.assertAlmostEqual(attacker_success_probability(0.10, 6), 0.00024280274536, places=12)
        self.assertAlmostEqual(attacker_success_probability(0.30, 24), 0.00081064957582, places=12)
        self.assertEqual(required_confirmations(0.10, 0.001), 5)
        self.assertEqual(required_confirmations(0.30, 0.001), 24)
        self.assertEqual(required_confirmations(0.45, 0.001), 340)


if __name__ == "__main__":
    unittest.main()
