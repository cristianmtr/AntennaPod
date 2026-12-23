package de.danoeh.antennapod.playback.service.internal;

import androidx.media3.session.CommandButton;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertArrayEquals;

@RunWith(RobolectricTestRunner.class)
public class NotificationButtonSlotsTest {
    @Test
    public void testRewindAndForwardShown() {
        assertArrayEquals(new int[] {CommandButton.SLOT_OVERFLOW, CommandButton.SLOT_OVERFLOW},
                MediaLibrarySessionCallback.assignCustomButtonSlots(true, true, 2));
    }

    @Test
    public void testCustomButtonsFillFreeSlots() {
        assertArrayEquals(new int[] {CommandButton.SLOT_BACK, CommandButton.SLOT_FORWARD,
                        CommandButton.SLOT_OVERFLOW, CommandButton.SLOT_OVERFLOW},
                MediaLibrarySessionCallback.assignCustomButtonSlots(false, false, 4));
        assertArrayEquals(new int[] {CommandButton.SLOT_FORWARD, CommandButton.SLOT_OVERFLOW},
                MediaLibrarySessionCallback.assignCustomButtonSlots(true, false, 2));
        assertArrayEquals(new int[] {CommandButton.SLOT_BACK},
                MediaLibrarySessionCallback.assignCustomButtonSlots(false, true, 1));
        assertArrayEquals(new int[0], MediaLibrarySessionCallback.assignCustomButtonSlots(false, false, 0));
    }
}
