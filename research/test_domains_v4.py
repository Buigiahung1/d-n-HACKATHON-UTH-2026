"""Fast invariant checks; no dataset access or training."""
import unittest

import numpy as np

from research.domains_v4 import bootstrap, weights


class DomainChecks(unittest.TestCase):
    def test_equal_mass(self):
        domains = np.array([0,0,0,1,1])
        labels = np.array([0,0,1,0,1])
        np.testing.assert_allclose(weights(domains, labels), [.625,.625,1.25,1.25,1.25])
        with self.assertRaises(ValueError):
            weights(domains[:-1], labels[:-1])

    def test_cluster_pairing(self):
        labels = np.array([True,False,True,False])
        speakers = np.array([0,0,1,1])
        flat = np.zeros(4)
        oracle = labels.astype(float)
        for a,b,expected in [(flat,oracle,.5),(oracle,flat,-.5),(oracle,oracle,0)]:
            ci = bootstrap(labels,speakers,[a,b])
            self.assertEqual(ci["valid"],2000)
            self.assertEqual(ci["ci95_mix_minus_target"],[expected,expected])
