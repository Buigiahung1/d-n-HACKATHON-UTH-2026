"""Character-level neural network for the binary SMS pilot."""
import unicodedata
from collections import Counter
import torch
from torch import nn
from torch.nn import functional as F
from sms_preprocessing import preprocess_message
MAX_LEN=384

def normalize(text):
    return unicodedata.normalize('NFC',preprocess_message(text)).casefold()

def fit_vocab(texts):
    counts=Counter(c for t in texts for c in normalize(t))
    return {c:i+2 for i,c in enumerate(sorted(c for c,n in counts.items() if n>=2))}

def encode(text,vocab):
    text=normalize(text)
    if len(text)>MAX_LEN:text=text[:MAX_LEN//2]+text[-MAX_LEN//2:]
    x=[vocab.get(c,1) for c in text]
    return x+[0]*(MAX_LEN-len(x))

class CharCNN(nn.Module):
    def __init__(self,vocab_size):
        super().__init__()
        self.embedding=nn.Embedding(vocab_size,32,padding_idx=0)
        self.convs=nn.ModuleList(nn.Conv1d(32,48,k,padding=k//2) for k in (3,5,7))
        self.head=nn.Sequential(nn.Linear(144,64),nn.ReLU(),nn.Dropout(.25),nn.Linear(64,2))
    def forward(self,x):
        e=self.embedding(x).transpose(1,2); mask=(x!=0).unsqueeze(1)
        return self.head(torch.cat([F.relu(conv(e)).masked_fill(~mask,0.).amax(2) for conv in self.convs],1))
