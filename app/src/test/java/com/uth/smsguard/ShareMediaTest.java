package com.uth.smsguard;

import org.junit.Test;
import static org.junit.Assert.*;

public class ShareMediaTest {
    @Test public void rejectsMissingGrantAndNonContent() {
        assertFalse(ShareMedia.allowed("file", "image/png", true));
        assertFalse(ShareMedia.allowed("https", "image/jpeg", true));
        assertFalse(ShareMedia.allowed("content", "audio/wav", false));
        assertFalse(ShareMedia.allowed("content", "video/mp4", true));
        assertTrue(ShareMedia.allowed("content", "audio/x-flac", true));
    }
    @Test public void matchesHeaderAndType() {
        assertTrue(ShareMedia.matches("audio/wav","audio/x-wav","RIFF1234WAVE".getBytes()));
        assertFalse(ShareMedia.matches("image/png","audio/wav","RIFF1234WAVE".getBytes()));
        assertFalse(ShareMedia.matches("audio/wav","audio/wav","RIFF1234AVI ".getBytes()));
        assertTrue(ShareMedia.matches("audio/flac","audio/flac","fLaC".getBytes()));
        assertFalse(ShareMedia.matches("image/png","image/png",new byte[0]));
        assertTrue(ShareMedia.matches("image/jpeg","image/jpeg",new byte[]{-1,-40,-1}));
        assertTrue(ShareMedia.matches("image/png","image/png",new byte[]{-119,80,78,71,13,10,26,10}));
    }
    @Test public void rejectsOversizedOrMissingData() {
        assertFalse(ShareMedia.matches("image/jpeg","image/jpeg",null));
        byte[] over = new byte[4400001];
        over[0]=-1; over[1]=-40; over[2]=-1;
        assertFalse(ShareMedia.matches("image/jpeg","image/jpeg",over));
    }
}
