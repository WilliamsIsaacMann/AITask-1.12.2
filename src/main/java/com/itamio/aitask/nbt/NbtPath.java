package com.itamio.aitask.nbt;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * Minimal SNBT-path helper: dot separated keys with optional [index] list
 * accessors, e.g. "Inventory[0].tag.display.Name".
 */
public final class NbtPath
{
    private NbtPath()
    {
    }

    private static final class Token
    {
        final String name;
        final List<Integer> indices = new ArrayList<Integer>();

        Token(String name)
        {
            this.name = name;
        }
    }

    private static List<Token> parse(String path)
    {
        List<Token> tokens = new ArrayList<Token>();
        if (path == null || path.isEmpty())
        {
            return tokens;
        }
        for (String raw : path.split("\\."))
        {
            String name = raw;
            Token token;
            int bracket = raw.indexOf('[');
            if (bracket >= 0)
            {
                name = raw.substring(0, bracket);
                token = new Token(name);
                String rest = raw.substring(bracket);
                while (rest.startsWith("["))
                {
                    int end = rest.indexOf(']');
                    if (end < 0)
                    {
                        break;
                    }
                    try
                    {
                        token.indices.add(Integer.parseInt(rest.substring(1, end).trim()));
                    }
                    catch (NumberFormatException ignored)
                    {
                    }
                    rest = rest.substring(end + 1);
                }
            }
            else
            {
                token = new Token(name);
            }
            tokens.add(token);
        }
        return tokens;
    }

    public static NBTBase get(NBTTagCompound root, String path)
    {
        NBTBase current = root;
        for (Token token : parse(path))
        {
            if (current == null)
            {
                return null;
            }
            if (current instanceof NBTTagCompound)
            {
                current = ((NBTTagCompound) current).getTag(token.name);
            }
            else if (current instanceof NBTTagList && token.name.isEmpty())
            {
                // allowed: path like "[0]"
            }
            else
            {
                return null;
            }
            for (int index : token.indices)
            {
                if (!(current instanceof NBTTagList))
                {
                    return null;
                }
                NBTTagList list = (NBTTagList) current;
                if (index < 0 || index >= list.tagCount())
                {
                    return null;
                }
                current = list.get(index);
            }
        }
        return current;
    }

    public static boolean set(NBTTagCompound root, String path, NBTBase value)
    {
        List<Token> tokens = parse(path);
        if (tokens.isEmpty())
        {
            return false;
        }
        NBTBase parent = root;
        for (int i = 0; i < tokens.size() - 1; i++)
        {
            parent = step(parent, tokens.get(i));
            if (parent == null)
            {
                return false;
            }
        }
        Token last = tokens.get(tokens.size() - 1);
        if (last.indices.isEmpty())
        {
            if (parent instanceof NBTTagCompound)
            {
                ((NBTTagCompound) parent).setTag(last.name, value);
                return true;
            }
            return false;
        }
        NBTBase listBase = parent;
        if (listBase instanceof NBTTagCompound)
        {
            listBase = ((NBTTagCompound) listBase).getTag(last.name);
        }
        for (int i = 0; i < last.indices.size() - 1; i++)
        {
            if (!(listBase instanceof NBTTagList))
            {
                return false;
            }
            NBTTagList list = (NBTTagList) listBase;
            int index = last.indices.get(i);
            if (index < 0 || index >= list.tagCount())
            {
                return false;
            }
            listBase = list.get(index);
        }
        if (!(listBase instanceof NBTTagList))
        {
            return false;
        }
        NBTTagList list = (NBTTagList) listBase;
        int index = last.indices.get(last.indices.size() - 1);
        if (index < 0 || index >= list.tagCount())
        {
            return false;
        }
        list.set(index, value);
        return true;
    }

    public static boolean remove(NBTTagCompound root, String path)
    {
        List<Token> tokens = parse(path);
        if (tokens.isEmpty())
        {
            return false;
        }
        NBTBase parent = root;
        for (int i = 0; i < tokens.size() - 1; i++)
        {
            parent = step(parent, tokens.get(i));
            if (parent == null)
            {
                return false;
            }
        }
        Token last = tokens.get(tokens.size() - 1);
        if (last.indices.isEmpty() && parent instanceof NBTTagCompound)
        {
            NBTTagCompound compound = (NBTTagCompound) parent;
            if (!compound.hasKey(last.name))
            {
                return false;
            }
            compound.removeTag(last.name);
            return true;
        }
        if (parent instanceof NBTTagCompound)
        {
            NBTBase base = ((NBTTagCompound) parent).getTag(last.name);
            if (base instanceof NBTTagList && !last.indices.isEmpty())
            {
                ((NBTTagList) base).removeTag(last.indices.get(last.indices.size() - 1));
                return true;
            }
        }
        return false;
    }

    private static NBTBase step(NBTBase current, Token token)
    {
        if (current instanceof NBTTagCompound)
        {
            current = ((NBTTagCompound) current).getTag(token.name);
        }
        for (int index : token.indices)
        {
            if (!(current instanceof NBTTagList))
            {
                return null;
            }
            NBTTagList list = (NBTTagList) current;
            if (index < 0 || index >= list.tagCount())
            {
                return null;
            }
            current = list.get(index);
        }
        return current;
    }
}
