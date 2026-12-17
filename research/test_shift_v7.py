"""Small numeric fixtures only; never included in measurements."""
import unittest
import numpy as np
from research.shift_v7 import centroids, cosine, feature_keys, fit_scale


class Shift(unittest.TestCase):
    def test_speakers_not_clips_are_the_unit(self):
        x=np.array([[0.,0],[0,0],[6,2],[3,4]])
        centers=centroids(x,np.array([False,False,False,True]),np.array([0,0,1,1]))
        np.testing.assert_allclose(centers,[[3.,1.],[3.,4.]])
        with self.assertRaises(ValueError):
            centroids(x,np.ones(4,dtype=bool),np.arange(4))

    def test_opposite_and_constant_contrasts(self):
        self.assertAlmostEqual(cosine(np.array([4.,-3]),np.array([-8.,6])),-1.)
        self.assertIsNone(cosine(np.zeros(2),np.ones(2)))
        np.testing.assert_allclose(fit_scale([np.array([[1.,-1],[1.,1]])]),[1,1])

    def test_duplicate_transformed_view_and_signed_zero(self):
        base=np.array([[[0.,1.],[1.,2.]]])
        other=np.array([[[3.,4.],[-0.,1.]]],dtype=np.float32)
        self.assertEqual(len(feature_keys(base)&feature_keys(other)),1)
        self.assertTrue(np.signbit(other[0,1,0]))
        with self.assertRaises(ValueError):
            feature_keys(np.array([[[1.,np.nan]]]))
