package com.bankvaluesorter;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

public class Launcher
{
    public static void main(String[] args) throws Exception
    {
        ExternalPluginManager.loadBuiltin(BankValueSorterPlugin.class);
        RuneLite.main(args);
    }
}
