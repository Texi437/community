package cn.linli.interest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FcmTest {
    @Test
    void repeatedScoresDoNotCountAsSeparateStartingCenters() {
        Fcm.Fit fit = Fcm.fit(new double[][] {
            {1, 0, 0, 0, 0, 1},
            {1, 0, 0, 0, 0, 1},
            {0, 1, 0, 0, 0, 1},
            {0, 0, 1, 1, 0, 0}
        });

        assertEquals(3, fit.distinctVectors());
        assertNull(fit.centers());
    }
}
